# MiniSpring IoC 核心设计与四模型说明（成员 1）

## 1. 问题模型：MiniSpring IoC 要解决什么？

在没有 IoC 容器的业务开发中，应用代码必须手动 `new` 所有协作者、按依赖顺序手工拼接构造器参数、自己维护单例缓存与资源释放顺序、并在修改实现类（如邮件通知切换为短信适配）时改动多处装配代码。

MiniSpring 将“**业务规则**”与“**对象治理**”明确切分：
- **业务模块职责**：定义业务接口、领域规则与具体实现类，在容器 `NEW` 状态通过 `register(...)`（或 `scan(...)`）声明需要托管的类。
- **框架容器职责**：通过 `BeanDefinitionRegistry` 登记元信息，通过 `DefaultBeanFactory`、`Scope`、`ReflectiveBeanCreator`、`LifecycleManager` 与 `ProxyFactory` 统一负责按需实例化、单构造器依赖注入、作用域控制、`@Init`/`@Destroy` 生命周期回调与接口代理包装。
- **为何必须 100% 解耦**：框架借助 Java 反射在运行时创建事先未知的具体类；接入新业务系统（如从 `demo-venue` 扩展到 `demo-library`）时，框架核心代码零修改。

---

## 2. 计算模型（案例一）：MiniSpring Bean 获取与生命周期规则

### 2.1 状态与核心数据结构
- 容器状态：$S \in \{\text{NEW}, \text{RUNNING}, \text{CLOSED}\}$
- 定义注册表：$R: \text{name} \mapsto \text{BeanDefinition}(\text{name}, \text{beanClass}, \text{scopeType})$，键唯一，禁止覆盖。
- 单例缓存：$C_{\text{singleton}}: \text{name} \mapsto \text{exposedObject}$（可能为代理）。
- 原始目标销毁栈：$D = [(n_1, t_1), (n_2, t_2), \dots, (n_k, t_k)]$，仅按成功初始化完成顺序追加单例的原始目标对象 $t_i$。
- 创建中路径集合：$P$（有序集合，记录当前递归依赖链）。

### 2.2 可计算规则表

| 操作 / 条件 | 输入与当前状态 | 判定与计算结果 | 状态变化与不变式 | 验证用例 |
| :--- | :--- | :--- | :--- | :--- |
| 显式注册 `register(n, c, scope)` | $S = \text{NEW}$ 且 $n \notin R$ | 写入 `BeanDefinition` | $R \leftarrow R \cup \{n \mapsto (n, c, scope)\}$；**不创建对象** | T01, T02 |
| 重复注册 / 非法状态注册 | $S \neq \text{NEW}$ 或 $n \in R$ | 抛 `ContainerStateException` / `BeanDefinitionException` | $R$ 保持不变，绝不覆盖 | EXTRA |
| 按名称获取 `getBean(n)` | $S = \text{RUNNING}$ 且 $n \in R$ | 交由 `Scope` 策略处理；若 `SINGLETON` 且 $n \in C$ 直接返回 $C[n]$，否则执行创建流程 | 成功则若单例写入 $C[n]$ 与 $D$；**失败绝不入 $C$ 且 $P$ 必复位** | T01, T02, T03 |
| 按类型获取 `getBean(T)` | 匹配集合 $M = \{n \in R \mid T.\text{isAssignableFrom}(R[n].\text{beanClass})\}$ | $|M|=0 \Rightarrow$ `NoSuchBeanDefinitionException`；$|M|>1 \Rightarrow$ `NoUniqueBeanDefinitionException`；$|M|=1 \Rightarrow$ 获取 $b$ 后检查 `T.isInstance(b)`，不满足（如按实现类取代理）抛 `BeanCreationException` | 保证对外类型安全与唯一性 | T01, T05, T11 |
| 构造器依赖解析 | 具体类且 `public` 构造器数 $= 1$ | 有 `@Qualifier(q)` 时精确查 $q$ 并校类型兼容；无 `@Qualifier` 时按参数类型唯一查找；禁止原始/值类型与 `null` 注入 | 内部递归直接走 `DefaultBeanFactory`，**不计入外部统计** | T04, T06, T13 |
| 循环依赖判定 | 创建 $n$ 时发现 $n \in P$ | 截取 $P$ 中从 $n$ 到末尾再拼接 $n$ 形成环路 $n \to \dots \to n$，抛 `CircularDependencyException` | `finally` 块保证从 $P$ 移除本次节点，后续正常创建不受影响 | T07 |
| 关闭容器 `close()` | $S = \text{CLOSED}$ | 直接返回（幂等） | $D$ 不再重复执行 | T08 |
| 关闭容器 `close()` | $S = \text{RUNNING}$ | $S \leftarrow \text{CLOSED}$，逆序遍历 $D$ 对原始目标 $t_i$ 调用 `@Destroy`；单个抛错时记录并继续清理其余项，最后清空 $C$ 与 $D$ 并汇总报错 | 每个成功初始化单例最多销毁一次；`PROTOTYPE` 不入 $D$ | T08 |

---

## 3. 框架层设计模式落地证据（成员 1 负责的 3 处）

| 模式/思想 | 解决的问题 | 关键类与接口 | 一次可观察执行过程 | 替代方案与权衡 |
| :--- | :--- | :--- | :--- | :--- |
| **工厂思想** | 容器在编译期不知道业务类，需要在运行时动态创建并装配未知 Bean | `BeanCreator`、`ReflectiveBeanCreator` | `getBean("consumer")` → 校验具体类与唯一 `public` 构造器 → 递归解析参数 `GreetingPort` → `constructor.newInstance(args)` 返回实例 | 若用 `switch(name)` 硬编码 `new`，接入新业务必须改框架代码，违背 100% 解耦要求；反射工厂的代价是异常需在运行时暴露并通过严格校验兜底 |
| **策略模式（框架）** | `SINGLETON` 与 `PROTOTYPE` 的对象缓存和复用规则不同，需要可替换且不污染工厂主流程 | `Scope`、`SingletonScope`、`PrototypeScope` | `DefaultBeanFactory` 根据 `BeanDefinition.scopeType()` 从 `EnumMap<ScopeType, Scope>` 选取策略并调用 `scope.get(name, objectFactory)`；`SingletonScope` 复用缓存，`PrototypeScope` 每次新建 | 若直接在 `DefaultBeanFactory` 内写满 `if/else`，扩展新作用域需修改核心工厂；策略模式让各作用域职责单一，代价值是多维护两个轻量策略类 |
| **外观模式** | 应用方不应直接操作注册表、工厂、装饰器、扫描器和生命周期清理器等多个内部子系统 | `MiniApplicationContext` | 应用仅通过 `try (MiniApplicationContext ctx = new MiniApplicationContext())` 依次调用 `register`/`scan`/`start`/`getBean`/`getBeanAccessStats`/`close` | 若把 `DefaultBeanDefinitionRegistry`、`DefaultBeanFactory`、`MetricsBeanFactory` 全部暴露给调用方，使用繁琐且易破坏状态机（如启动后注册）；外观封装统一入口与状态守卫 |

---

## 4. 显式注册与 `@Component` 目录扫描的统一架构

框架严格区分**三个阶段**：
1. **发现与登记**（`register(...)` 或 `DirectoryComponentScanner.scan(...)`）：只产出 `BeanDefinition` 并统一写入同一个 `BeanDefinitionRegistry`，绝不提前 `new` 对象、不触发 `@Init`、不创建代理；两种来源重名时统一抛 `BeanDefinitionException`。
2. **创建与装配**（`DefaultBeanFactory` + `ReflectiveBeanCreator` + `Scope`）：首次 `getBean` 或递归解析依赖时按需执行。
3. **生命周期与增强**（`LifecycleManager` + `ProxyFactory`）：统一在原始目标上执行 `@Init`，按需包装 JDK 动态代理，容器关闭时对原始目标逆序执行 `@Destroy`。

因此，新增自动扫描只是扩展了 `BeanDefinition` 的**定义来源**，没有另起一套创建逻辑，也没有让 `minispring-core` 反向依赖任何业务模块。

---

## 5. 框架层设计决策记录（ADR-01）

- **决策议题**：单例缓存中应如何存放“原始目标对象”与“JDK 动态代理对象”？
- **最终方案**：`SingletonScope` 缓存对外暴露对象（已代理则为 `$Proxy`，未代理则为原始目标），同时 `DefaultBeanFactory` 在 `initializedSingletons` 列表中保存 `ManagedSingleton(name, rawTarget, exposedObject)`，使 `@Init` 与 `@Destroy` 始终作用于 `rawTarget`，对外获取与注入始终返回 `exposedObject`。
- **放弃的替代方案**：只维护一个 `Map<String, Object>` 存代理对象，销毁时反射调用代理对象上的 `@Destroy`。
- **放弃理由**：JDK 动态代理只实现业务接口，`@Destroy` 往往定义在实现类而非业务接口上，且经代理调用销毁可能误触发 `@Monitored` 拦截链或找不到实现类方法。显式分离 `rawTarget` 与 `exposedObject` 彻底消除了代理与目标混淆问题，并使按具体实现类请求已代理 Bean 时能立即给出清晰的类型错误提示（T11）。
