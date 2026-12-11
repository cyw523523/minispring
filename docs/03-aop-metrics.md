# MiniSpring AOP 代理与访问统计装饰器设计说明（成员 2）

## 1. 问题模型：AOP 与访问统计要解决什么？

业务实现类（场地登记、图书借阅）里存在两类与业务规则无关的**横切关注点**：

1. **调用可观察性**：每一次业务调用需要留下「进入、耗时、退出」的痕迹，用于排障与验收；若把 `System.out.println` 写进业务方法，日志与业务规则被焊死在一起，无法关闭、无法断言、无法统一格式。
2. **访问计量**：容器需要回答「对外一共取了多少次 Bean、成功多少次、失败多少次」；若把计数字段塞进 `DefaultBeanFactory`，计量策略与创建逻辑耦合，且极易在「按类型查找 → 内部再按名称查找」的递归委托中重复计数。

MiniSpring 的切分方式是：

- **业务模块**：只写业务规则，在**实现类的 public 方法**上标注 `@Monitored` 表达「此处需要增强意图」，不写任何日志/计时/计数代码。
- **框架 `aop/` 包**：`JdkProxyFactory` 在容器装配阶段对标注类生成 **JDK 动态代理**，把 `LoggingInterceptor`、`TimingInterceptor` 以**固定顺序**插入调用链，横切逻辑集中在框架内，业务类零侵入。
- **框架 `metrics/` 包**：`MetricsBeanFactory` 以**装饰器**方式包装 `BeanFactory`，只做「计数 + 转发」，不改变作用域、不改变代理语义、不吞异常。

**为什么必须用代理而不是在业务类里加代码**：课程要求验证「设计模式真实落地」。代理让横切行为可替换（换一个拦截器即换日志格式）、可关闭（不标注 `@Monitored` 即零开销）、可断言（统一写入 `InvocationRecorder`），而业务主流程与 3 号/4 号的实现代码保持原样。

---

## 2. 执行模型：一次被增强的调用如何推进？

### 2.1 状态与数据结构

- 拦截器链：$L=[I_{\text{log}}, I_{\text{time}}]$，顺序固定，**日志在外层、计时在内层**，由 `JdkProxyFactory` 构造后不可变（`List.copyOf`）。
- 单次调用上下文：`DefaultMethodInvocation`，字段为 $(\text{target}, m, \text{args}, L, r, i, \text{done})$，其中 $i$ 为责任链游标，$\text{done}$ 为目标方法执行标记。
- 轨迹序列：$T$，由 `InvocationRecorder` 追加 `InvocationEvent(phase, targetClassName, methodName, durationNanos, error)`。
- 标准轨迹：$T = [\text{LOG\_ENTER}, \text{TIMER\_START}, \text{TARGET}, \text{TIMER\_END}, \text{LOG\_EXIT}]$。

### 2.2 可计算规则表

| 操作 / 条件 | 输入与判定 | 计算结果 | 不变量 | 验证用例 |
| :--- | :--- | :--- | :--- | :--- |
| 是否需要代理 `requiresProxy(c)` | 遍历 `c.getMethods()`，存在「非接口声明、非 `static`、带 `@Monitored`」的方法 | `true`，容器才会调用 `createProxy` | 未标注类零开销，不进代理分支 | T09, E05 |
| 创建代理 `createProxy(target, c)` | $c$ 的类层次（含父类）实现的全部接口集合 $I_c$ | $I_c=\varnothing$ 且存在 `@Monitored` ⇒ 抛 `AopProxyException`；否则 `Proxy.newProxyInstance(c.getClassLoader(), I_c, handler)` | 绝不使用 CGLIB/字节码增强库 | T11, E05 |
| 方法分派 | 代理收到接口方法 $m$ | `Object` 方法（`equals/hashCode/toString`）直接委托原始目标；否则用同名同参 `c.getMethod` 映射到实现类方法 $m'$ | 映射不到或 $m'$ 未标注 ⇒ **直接放行**，不建链、不记轨迹 | T09 |
| 链推进 `proceed()` | $i < |L|$ | 取 $L[i]$，$i \mathrel{+}= 1$，调用 `interceptor.invoke(this)`（递归推进） | 每次调用新建上下文，$i$ 从 0 开始 | T09 |
| 链尾执行目标 | $i = |L|$ 且 $\text{done}=\text{false}$ | 先记 `TARGET`，再 `method.invoke(target, args)`，置 $\text{done}=\text{true}$ | **目标方法单次调用只执行一次**；$\text{done}=\text{true}$ 后再 `proceed()` 抛 `IllegalStateException` | T09, T09 补充 |
| 正常返回 | 目标返回 $v$ | `TIMER_END(duration, null)`、`LOG_EXIT(null)` 依次写入 | 五段轨迹齐全且顺序固定 | T09 |
| 目标抛异常 | 目标抛 $e$ | `InvocationTargetException` 解包后**原样** `throw e`；`TIMER_END(duration, e)`、`LOG_EXIT(e)` 在 `finally` 中写入 | 调用方收到同一异常实例，绝不包装成框架异常 | T10 |
| 对外取 Bean `getBean(name)` | 装饰器入口 | `total++`，成功 `success++`，失败 `failed++` 并原样抛出 | `total == success + failed` | T12 |
| 按类型取 Bean `getBean(T)` | 装饰器入口 | 同上，仅计 1 次；内部委托**不再次经过装饰器** | 不重复计数 | T12, T13 |
| 统计快照 `getStats()` | 任意时刻 | 返回新的不可变 `BeanAccessStats` | 读取本身不计入统计，历史快照不随后续访问改变 | T12 |

---

## 3. 关键类职责

| 类 | 所在包 | 职责 | 关键约束 |
| :--- | :--- | :--- | :--- |
| `JdkProxyFactory` | `aop` | 代理工厂：判定是否需要代理、生成 JDK 代理、分派「增强 / 放行」 | 只用 `java.lang.reflect.Proxy`；无接口时抛 `AopProxyException` |
| `DefaultMethodInvocation` | `aop` | 单次调用的责任链推进载体 | 每次调用新建；目标方法只执行一次；业务异常零包装 |
| `LoggingInterceptor` | `aop` | 外层：写 `LOG_ENTER`，`finally` 写 `LOG_EXIT` | 不吞异常 |
| `TimingInterceptor` | `aop` | 内层：写 `TIMER_START`，`finally` 写带耗时的 `TIMER_END` | 不吞异常，耗时用 `System.nanoTime()` |
| `MetricsBeanFactory` | `metrics` | 装饰 `BeanFactory`，统计对外访问 | 组合而非继承；不改作用域/代理语义；异常原样抛出 |

**可观察性约定**：所有轨迹统一落到 `InvocationRecorder`，测试用 `recorder.getPhases()` 精确断言顺序。框架与测试代码均不使用 `System.out.println` 作为验证手段（AGENTS.md 第 1.6 条：必须以断言记录器或可观察替身验证）。

---

## 4. 图 4：AOP 与业务调用时序图

源码见 `docs/diagrams/04-aop-invocation-sequence.mmd`（Mermaid），已在图中用 `alt` 分支同时表达**正常返回**与**异常传播**两条路径：

```mermaid
sequenceDiagram
    actor Client as 业务调用方
    participant Proxy as 代理对象 $Proxy
    participant Inv as DefaultMethodInvocation
    participant Log as LoggingInterceptor
    participant Time as TimingInterceptor
    participant Rec as InvocationRecorder
    participant Target as 原始目标对象

    Client->>Proxy: reserve("A01", "体育馆", "leader")
    Proxy->>Proxy: 接口方法 -> 实现类方法映射
    alt 实现类方法未标注 @Monitored
        Proxy->>Target: 反射直接调用
        Target-->>Proxy: 返回值
        Proxy-->>Client: 返回值（零轨迹）
    else 已标注 @Monitored
        Proxy->>Inv: new DefaultMethodInvocation(...)
        Inv->>Log: invoke(invocation)
        Log->>Rec: LOG_ENTER
        Log->>Inv: proceed()
        Inv->>Time: invoke(invocation)
        Time->>Rec: TIMER_START
        Time->>Inv: proceed()
        Inv->>Rec: TARGET
        Inv->>Target: method.invoke(target, args)
        alt 正常返回
            Target-->>Inv: 返回值
            Inv-->>Time: 返回值
            Time->>Rec: TIMER_END(durationNanos, null) [finally]
            Time-->>Log: 返回值
            Log->>Rec: LOG_EXIT(null) [finally]
            Log-->>Proxy: 返回值
            Proxy-->>Client: 返回值
        else 抛运行时异常
            Target--xInv: 业务异常
            Inv-->>Time: throw 原异常
            Time->>Rec: TIMER_END(durationNanos, error) [finally]
            Time-->>Log: throw 原异常
            Log->>Rec: LOG_EXIT(error) [finally]
            Log-->>Proxy: throw 原异常
            Proxy-->>Client: throw 同一异常实例
        end
    end
```

---

## 5. 设计模式辨析（成员 2 负责的 3 处）

| 模式 | 解决的问题 | 关键类 | 一次可观察执行过程 | 伪实现与替代方案 |
| :--- | :--- | :--- | :--- | :--- |
| **代理模式** | 横切逻辑必须加在业务方法前后，但业务类不能感知、不能改代码 | `ProxyFactory`、`JdkProxyFactory`、JDK `Proxy` | 容器 `createProxy` 生成 `$Proxy` 并缓存；调用 `reserve(...)` 时 `InvocationHandler.invoke` 接手 | 严禁静态写死代理类，或引入 CGLIB 生成子类代理；JDK 代理的代价是**只能增强接口方法**，这正好与「业务对外只暴露接口」契约一致 |
| **责任链模式** | 多个拦截器的执行顺序与嵌套关系必须可组合、可扩展，而不是在工厂里写两个 `if` 依次调用 | `MethodInterceptor`、`MethodInvocation.proceed()`、`DefaultMethodInvocation` | `proceed()` 取 `L[i]` 递归推进：Log → Time → 目标，栈式回退形成 `timer-end → log-exit` 逆序 | 若在工厂里硬编码 `log(); timer(); target();`，新增拦截器要改工厂且无法保证 `finally` 语义；责任链把「顺序」变成数据结构 |
| **装饰器模式** | 访问统计要在**不修改** `DefaultBeanFactory` 的前提下叠加，且能被自由组合、移除 | `BeanFactory`、`MetricsBeanFactory` | `MetricsBeanFactory.getBean(...)` 计数后委托内部 `DefaultBeanFactory`，返回值与异常原样透传 | 若把 `total/success/failed` 字段塞进 `DefaultBeanFactory`，统计与创建耦合、无法整体摘除；装饰器保持同一接口，可层层叠加 |

**三者的区别（评审常见混淆点）**：

- **代理**关心「调用方与目标之间插入一层」，被插入的是**整个对象**；
- **责任链**关心「一层内部多个处理器如何按序推进」，被组织的是**拦截器列表**；
- **装饰器**关心「同一接口的增强实现如何包装原实现」，被包装的是**工厂本身**，且计数发生在**方法调用边界**而非业务方法执行期间。

`MetricsBeanFactory` 统计的是「容器对外访问次数」，`LoggingInterceptor` 记录的是「业务方法被调用的轨迹」，两者职责不重叠、也不互相计数（`getBean` 触发的依赖解析不进入拦截链）。

### 与 Spring AOP 的边界对照

| 维度 | 本工程 | Spring AOP / AspectJ |
| :--- | :--- | :--- |
| 代理技术 | **仅** JDK 动态代理 | JDK 代理或 CGLIB 子类代理 |
| 织入点表达 | **仅** 实现类方法上的 `@Monitored` 标记 | 切点表达式（`execution(...)`、`@annotation(...)`） |
| 拦截器顺序 | **硬编码固定** 日志外层 → 计时内层 | `@Order`、`Ordered` 接口动态排序 |
| 事务/自调用 | 不支持，也不实现 | 声明式事务、`AopContext` 自调用增强 |
| 目标 | 教学内核，行为完全可断言 | 生产级框架 |

任务书 §3.2 与本表逐条对应：**不做 CGLIB、不做切点表达式、不做事务、不做自调用增强**。

---

## 6. 设计决策记录

### ADR-02：异常退出路径的可观察性如何保证？

- **决策议题**：业务方法抛异常时，`LOG_EXIT` / `TIMER_END` 是否必须写入？如何证明写了？
- **最终方案**：两个拦截器统一使用 `catch (Throwable e) { error = e; throw e; } finally { record(..., error); }` 结构；`InvocationEvent.ofDuration(phase, cls, method, durationNanos, error)` 携带异常实例。测试用 `assertSame(thrown, events.get(4).error())` 断言**同一实例**。
- **放弃的替代方案**：在 `catch` 块里记录并 `return null`。
- **放弃理由**：吞异常会破坏「业务异常原样传播」契约，调用方将收到 `null` 而不是异常，属于典型的「为通过构建而放水」。

### ADR-03：`@Monitored` 的判定依据放在接口还是实现类？

- **决策议题**：注解标在业务接口方法上，还是实现类方法上？
- **最终方案**：注解标在**实现类 public 方法**上；代理收到接口方法后用 `beanClass.getMethod(同名, 同参)` 映射回实现类方法，据其注解判定是否建链。接口方法（如 `VenueOperations.reserve`）保持零注解，接口保持纯净。
- **放弃的替代方案**：在接口方法上标注，代理直接读接口方法的注解。
- **放弃理由**：接口由 3 号/4 号冻结并对外发布，把增强策略写进接口会把「框架实现细节」泄漏进业务契约；且同一接口可有多个实现类，增强与否应属实现类自治。映射方案的代价是需要处理「映射不到」的默认方法，此时按**直接放行**处理，语义最安全。

### ADR-04：代理对象与原始目标的可访问性差异

- **决策议题**：目标类可能不是 `public`（例如包内可见的实现类），反射调用会 `IllegalAccessException`。
- **最终方案**：`DefaultMethodInvocation.invokeTargetMethod` 在 `!canAccess(target)` 或目标类非 `public` 时执行 `method.trySetAccessible()`，再反射调用。
- **边界说明**：该处理**只解除可访问性屏障**，不扩大增强范围——是否进入拦截链完全由 `@Monitored` 决定，非 public 方法不可能成为接口代理的目标方法。业务异常仍然解包后原样抛出。

---

## 7. 验收用例与实测结果（T09–T13）

> 编号与 `TASKS.md`/任务书及 5 号 `AopMetricsAcceptanceTest` 严格对齐：**T09** 拦截顺序与未标注放行、**T10** 异常原样传播与 `finally` 退出、**T11** 注入仍为代理且按实现类获取失败、**T12** 访问统计、**T13** 递归不计数与装饰器语义不变；异常场景沿用 5 号的 **E05** 编号。

| 用例 | 断言要点 | 测试类 |
| :--- | :--- | :--- |
| **T09** | 轨迹严格等于 `[LOG_ENTER, TIMER_START, TARGET, TIMER_END, LOG_EXIT]`；目标方法计数为 1；`TIMER_END` 携带真实耗时 | `AopInterceptorChainTest`、`AopMetricsAcceptanceTest`（5 号） |
| T09 | 未标注 `@Monitored` 的方法直接放行，`recorder.getPhases()` 为空 | `AopInterceptorChainTest`、`AopMetricsAcceptanceTest`（5 号） |
| T09 补充 | 单次上下文重复 `proceed()` 抛 `IllegalStateException`，目标不再执行、不再产生轨迹 | `AopInterceptorChainTest` |
| T09 补充 | `Object` 方法委托原始目标、不进拦截链；接口本身不构成代理依据 | `AopInterceptorChainTest` |
| **T10** | 异常**同一实例**传播；异常路径下 `TIMER_END` / `LOG_EXIT` 仍写入且携带该异常 | `AopInterceptorChainTest`、`AopMetricsAcceptanceTest`（5 号） |
| **T11** | 注入到其他 Bean 的仍是接口代理；按实现类获取已代理 Bean 抛 `BeanCreationException` | `AopContainerIntegrationTest`、`AopMetricsAcceptanceTest`（5 号） |
| T11 补充 | 容器对外暴露 `$Proxy`；`close()` 对**原始目标**执行一次 `@Destroy` | `AopContainerIntegrationTest` |
| **E05** | 有 `@Monitored` 但无接口时 `AopProxyException`，消息含类名与 `interface` | `AopInterceptorChainTest`、`FrameworkExceptionAcceptanceTest`（5 号） |
| **T12** | 两种对外入口各计 1 次；失败计数 +1 且异常原样抛出；`total == success + failed` | `MetricsDecoratorTest`、`AopMetricsAcceptanceTest`（5 号） |
| T12 补充 | `getStats()` 快照不可变且不自增计数；容器 `getBeanAccessStats()` 完整暴露统计 | `MetricsDecoratorTest` |
| **T13** | `getBean(Class)` 只计 1 次（不重复计数）；构造器依赖的内部递归解析不计入统计 | `MetricsDecoratorTest`、`AopMetricsAcceptanceTest`（5 号） |
| T13 补充 | 装饰后作用域语义不变（singleton 同实例 / prototype 每次新实例）、代理语义不变 | `MetricsDecoratorTest`、`AopMetricsAcceptanceTest`（5 号） |
| 架构门禁 | `aop/` 与 `metrics/` 零业务依赖、零第三方容器/字节码库；代理类名位于 `jdk.proxy`；`@Monitored` 为 `RUNTIME` | `AopArchitectureGuardTest` |

`mvn clean verify` 实测（本机 JDK 21.0.10 / Maven 3.9.15，提交 `80551ba`）：

```
minispring-core   : Tests run: 14, Failures: 0, Errors: 0, Skipped: 0
minispring-tests  : Tests run: 24, Failures: 0, Errors: 0, Skipped: 0
  ├─ AopInterceptorChainTest        6
  ├─ MetricsDecoratorTest           7
  ├─ AopContainerIntegrationTest    2
  ├─ AopArchitectureGuardTest       4
  └─ BaselineArchitectureAndContractTest 5
BUILD SUCCESS
```

> 上表是本分支（成员 2 交付范围）的实测记录。合入 `main` 后的全项目汇总数字（T01–T18、E01–E05 与两套业务用例）由 5 号在 `docs/06-patterns-and-tests.md` 统一登记，避免同一份文档里出现重复且易失真的计数。

---

## 8. 已知限制与合龙状态

1. **仅支持接口代理**：类未实现任何接口时无法增强（`AopProxyException`），与任务书 §3.2 一致。
2. **不支持自调用增强**：`this.xxx()` 直接走原始对象，绕过代理；这是 JDK 代理的固有边界，任务书明确不做。
3. **拦截器顺序不可配置**：日志外层、计时内层为硬编码固定顺序，不提供 `@Order`。
4. **`@Monitored` 只识别实现类方法**：接口方法标注不生效（ADR-03）。
5. **合龙已完成**：`MiniApplicationContext` 默认构造器已接上 `new JdkProxyFactory(invocationRecorder)`（提交 `b1c1ad9`，1 号 在 PR #1 合并后完成），业务方直接 `new MiniApplicationContext()` 即可获得 `@Monitored` 代理，业务模块零改动。`AopContainerIntegrationTest` 保留三参构造器写法，用于单独验证「显式注入自定义 `ProxyFactory`」这条扩展路径。
