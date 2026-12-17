# 交叉红队审查报告：成员 1 的 IoC 内核（审查方：成员 2 郑淇睿）

- **审查对象**：`main` 上成员 1 的 IoC 内核，重点 `DefaultBeanFactory`、`ReflectiveBeanCreator`、`LifecycleManager`、`SingletonScope`、`PrototypeScope`、`DefaultBeanDefinitionRegistry`、`DirectoryComponentScanner`、`MiniApplicationContext`（审查基线 `b1c1ad9`，与当前 `main` 合入版本一致）
- **审查依据**：`AGENTS.md` 第 1–4 节与 `TASKS.md` 中成员 2 的红队任务（「用 AI 编写刁钻故障用例：创建失败不入单例缓存、循环依赖复位后再次创建成功、部分 `@Destroy` 抛异常仍继续逆序清理」）
- **交付物**：`minispring-tests/.../IocRedTeamAdversarialTest.java`（6 个对抗用例，随 PR #5 提交）
- **审查结论**：**通过**。三个必查场景均无缺陷；另发现 2 项非阻断边界问题、1 项行为观察，见第 3 节，建议由 1 号 决定是否修复或写入已知限制。

---

## 1. 必查场景与实测证据

| 场景 | 对抗用例 | 断言要点 | 结果 |
| :--- | :--- | :--- | :---: |
| 创建失败不入单例缓存（构造器入口） | `红队(2-1)` | 构造器首次抛 `IllegalStateException` ⇒ 首次获取 `BeanCreationException`；再次获取成功且两次为同一实例；构造器共尝试 2 次；`close()` 只销毁最终成功实例 | 通过 |
| 创建失败不入单例缓存（`@Init` 入口） | `红队(2-2)` | `@Init` 首次失败不入缓存、不登记销毁；重试成功并缓存同一实例；`@Init` 共 2 次；销毁恰好 1 次 | 通过 |
| 创建失败不入缓存（依赖链入口） | `红队(2-3)` | `ChainA` 依赖的 `FlakyInitBean` 首次 `@Init` 失败时，`ChainA` 构造器调用次数为 0（不继续构造上层 Bean）；重试成功；销毁顺序严格逆序 `chainA → flakyInit` | 通过 |
| 循环依赖复位后再次创建成功 | `红队(2-4)` | 跨作用域环 `proto(PROTOTYPE) ↔ single(SINGLETON)`：两个入口分别报 `proto -> single -> proto` 与 `single -> proto -> single`；失败后无关 Bean 正常创建；再次触发环路仍报同样的完整路径（无脏标记） | 通过 |
| 部分 `@Destroy` 抛异常仍继续逆序清理 | `红队(2-5)` | 三个单例按 `a,b,c` 初始化；`c`、`b` 的 `@Destroy` 抛异常时，`a` 仍被执行；销毁顺序 `c → b → a`；`close()` 汇总消息含 `c boom`、第二个异常以 suppressed 保留；`close()` 再次调用幂等 | 通过 |
| 代理与原始目标分离下的生命周期 | `红队(2-6)` | `@Monitored` Bean 的 `@Init` 发生在对外暴露代理之前且作用于原始目标；`@Destroy` 只作用于原始目标，不进入 AOP 拦截链（`InvocationRecorder` 零轨迹） | 通过 |

全量回归（`mvn clean verify`，提交本次审查用例后）：core 14 + tests 72 = **86 个用例全绿**（原 80 个 + 本审查 6 个）。

---

## 2. 逐项代码走查要点（均已验证或确认符合契约）

1. `SingletonScope.get` 中 `objectFactory.getObject()` 抛异常时不执行 `put` —— 这是「失败不入缓存」的结构性保证。
2. `DefaultBeanFactory.createInitializeAndWrap` 用 `try/finally` 无条件 `beansInCreation.remove(beanName)`，且 `initializedSingletons.add` 在 `@Init`、代理包装都成功之后 —— 循环依赖复位与销毁栈隔离均正确。
3. 循环路径由 `beansInCreation`（`LinkedHashSet`）从重复 Bean 开始截取并追加自身，消息与列表均完整。
4. `destroySingletons` 先整体快照再清空 `initializedSingletons` 与各 `Scope`，单个销毁异常只记入 `errors` 不中断循环，最后以第一条为主异常、其余为 suppressed 汇总抛出。
5. `MiniApplicationContext.close()` 状态先置 `CLOSED` 再清理，重复调用直接返回 —— 幂等成立。
6. `DirectoryComponentScanner` 仅处理 `file:` 协议目录、`Class.forName(..., false, ...)` 不触发初始化、过滤接口/抽象类/枚举/非静态内部类，命名为首字母小写、作用域 `SINGLETON`，与 `register(...)` 共用同一个注册表 —— 符合任务书第 3.2 节。

---

## 3. 非阻断边界发现（未写成断言，避免把缺陷固化为期望行为）

### F1（低）：包内可见（非 `public`）实现类无法被容器实例化

- **现象**：注册一个 `static class Hidden`（类本身包内可见，但构造器、`@Init`、`@Destroy` 均为 `public`）后，`getBean("hidden")` 抛：

  ```
  BeanCreationException: Failed to instantiate bean [hidden] of class [probe.Probe$Hidden]
  ```

- **原因**：`ReflectiveBeanCreator` 的 `constructor.newInstance(args)` 与 `LifecycleManager` 的 `method.invoke(rawTarget)` 未做可访问性放宽；跨包反射时目标类非 `public` 会在访问检查阶段失败。
- **与契约的关系**：任务书只要求「具体类 + 恰好一个 `public` 构造器」，未要求类本身 `public`；因此这是**边界缺陷**，但当前 3/4 号 的业务实现与 5 号 全部夹具都是 `public`，不影响任何验收用例。
- **建议**：二选一 —— ① 在 `ReflectiveBeanCreator` 与 `LifecycleManager` 中对构造器/生命周期方法 `trySetAccessible()`（2 号 在 AOP 反射调用里已用同样做法，见 ADR-04）；② 在 `AGENTS.md`/任务书里明确「实现类必须 `public`」并保持现状。**未改 1 号 的包，待 1 号 拍板。**

### F2（低）：代理创建失败时，已执行 `@Init` 的原始对象不会被 `@Destroy`

- **现象**：类标注 `@Monitored` 但未实现任何接口（按任务书 §3.2 必须抛 `AopProxyException`），实测：

  ```
  getBean threw: AopProxyException
  inits=1 destroys=0
  ```

- **原因**：`DefaultBeanFactory.createInitializeAndWrap` 的顺序是「实例化 → `@Init` → `createProxy`」，代理失败发生在 `@Init` 之后，此时对象既未进入单例缓存、也未进入 `initializedSingletons` 销毁栈。
- **与契约的关系**：失败对象确实未进入缓存（符合 §3.1），但 `@Init` 的副作用没有对应的 `@Destroy` 清理；属于错误配置路径上的资源泄漏，非验收阻断项。
- **建议**：可选 —— ① 在 `createProxy` 失败的分支中补调该原始对象的 `@Destroy`（或把它放进错误聚合）；② 或将代理创建提前到 `@Init` 之前，失败时不产生副作用。**未改，待 1 号 决定。**

### F3（观察）：同一 Bean 上多个 `@Destroy` 方法时，首个抛异常会短路其余同 Bean 的销毁方法

- **现象**：`LifecycleManager.invokeDestroyMethods` 逐个 `invoke`，循环内直接抛出第一个异常。任务书只要求「其余**单例**」继续清理（已由 `红队(2-5)` 验证通过），未规定同 Bean 多方法的行为。
- **建议**：若不打算支持同 Bean 多 `@Destroy`，可在文档里声明「每个 Bean 最多一个 `@Init` 与一个 `@Destroy` 方法」。

---

## 4. 红线自查（审查方）

- 未修改 `minispring-core/.../core/` 下任何 1 号 的代码，仅新增测试与文档；
- 新增用例只用 JDK + JUnit 5，不引入 Mockito 等新依赖；
- 用例用计数器与 `InvocationRecorder` 断言，无 `System.out.println` 验证；
- 未弱化、跳过或删除任何既有验收测试。
