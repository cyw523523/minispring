# 十一处设计模式应用矩阵、测试验收结果与 AI 辅助开发说明

## 一、十一处常用设计模式应用总矩阵（严格对齐任务书第 5 节）

本项目完整落地任务书规定的**十一处必做应用**（框架层 6 处 + 业务层 5 处），覆盖十类常用设计思想，每处均对应真实工程变化点并通过自动化测试提供可观察证据：

| 序号 | 层次 | 模式 / 思想 | 解决的真实问题 | 关键类与接口 | 一次可观察执行过程 | 替代方案与收益/代价 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | 框架 | **工厂思想** | 容器编译期未知业务类，需在运行时通用创建并装配 Bean | `BeanCreator`、`ReflectiveBeanCreator` | `getBean("venueService")` 校验唯一 `public` 构造器 → 递归解析参数 → 反射 `newInstance` | 替代方案：硬编码 `switch(name)` 创建；收益：接入新业务时框架零修改；代价：构造器错误延后至运行时校验 |
| 2 | 框架 | **策略模式** | `SINGLETON` 与 `PROTOTYPE` 缓存与实例创建规则不同 | `Scope`、`SingletonScope`、`PrototypeScope` | `DefaultBeanFactory` 按 `ScopeType` 分派：`SingletonScope` 复用缓存（T02），`PrototypeScope` 每次新建（T03） | 替代方案：在工厂中写满 `if/else`；收益：作用域策略独立演化；代价：增加轻量策略类 |
| 3 | 框架 | **外观模式** | 屏蔽注册表、工厂、装饰器、扫描器与销毁器协作细节 | `MiniApplicationContext` | 应用统一经 `try-with-resources` 顺序调用 `register`/`scan`/`start`/`getBean`/`getBeanAccessStats`/`close` | 替代方案：调用方手工拼装各子系统；收益：统一入口并由状态机强制守卫合法生命周期；代价：对外 API 需提前冻结 |
| 4 | 框架 | **代理模式** | 不修改业务类源码即可为 `@Monitored` 方法附加增强 | `ProxyFactory`、`JdkProxyFactory`、JDK `Proxy` | `createProxy` 生成实现业务接口的 `$Proxy`；经接口注入与调用触发增强，按具体类获取明确报错（T11） | 替代方案：手写静态代理类或业务类侵入埋点；收益：业务零侵入、通用适配任意接口；代价：仅支持接口方法，不支持自调用 |
| 5 | 框架 | **责任链模式** | 多种增强逻辑按固定嵌套顺序执行并保证异常退出语义 | `MethodInterceptor`、`MethodInvocation`、`DefaultMethodInvocation`、`LoggingInterceptor`、`TimingInterceptor` | 每次代理调用新建上下文，`proceed()` 依次推进 `LOG_ENTER → TIMER_START → TARGET → TIMER_END → LOG_EXIT`（T09/T10） | 替代方案：硬编码顺序调用两个函数；收益：拦截器可插拔组合且 `finally` 嵌套清晰；代价：每次调用多一次上下文对象分配 |
| 6 | 框架 | **装饰器模式** | 无侵入统计对外 `getBean` 成功/失败次数，不污染核心工厂 | `BeanFactory`、`MetricsBeanFactory`、`BeanAccessStats` | 包装 `DefaultBeanFactory`，对外 `getBean(String)` 与 `getBean(Class)` 各计 1 次，内部递归不计数（T12/T13） | 替代方案：在 `DefaultBeanFactory` 塞入计数字段；收益：职责纯粹、不改创建与作用域语义；代价：需严防内外层互相委托导致双计数 |
| 7 | 业务 | **策略模式** | 学生（14 天）与教师（30 天）适用不同借期规则 | `BorrowPolicy`、`StudentBorrowPolicy`、`TeacherBorrowPolicy`、`BorrowPolicyRouter` | `BorrowPolicyRouter.policyFor(readerType)` 从 `EnumMap` 路由策略返回 `14` 或 `30`（T15、L01/L02） | 替代方案：在服务中 `if/else` 判身份；收益：新增读者身份不改借阅主流程；代价：小类数量增多 |
| 8 | 业务 | **状态模式** | 图书三态 `AVAILABLE`/`BORROWED`/`MAINTENANCE` 决定合法操作与迁移 | `Book`、`BookState`、`BaseBookState`、`AvailableState`、`BorrowedState`、`MaintenanceState` | `book.borrow()`/`returnBook()` 委托当前 `BookState`，非法迁移由 `BaseBookState` 抛 `BorrowRejectedException` 且零副作用（T15、L03–L05） | 替代方案：枚举 + `switch` 写在服务类；收益：消除巨型分支、状态不变式内聚；代价：需维护 4 个状态类 |
| 9 | 业务 | **模板方法模式** | 借阅主流程步骤固定，同时允许子类扩展提交后钩子 | `AbstractBorrowWorkflow`（`final execute`）、`StandardBorrowWorkflow`（覆写 `afterBorrowCommitted`） | 固定执行 `validate → locate → resolvePolicy → commitBorrow → afterBorrowCommitted → publish` | 替代方案：全部平铺进 `LibraryService`；收益：冻结不变量顺序同时保留可观察扩展点；代价：引入继承层次 |
| 10 | 业务 | **观察者模式** | 借阅成功后的通知与审计逻辑与借阅主流程解耦 | `BorrowSucceededEvent`、`BorrowEventListener`、`BorrowEventPublisher`、`NoticeListener`、`AuditListener` | 仅借阅成功时同步广播 1 次事件，两监听器各执行 1 次；失败绝不发布（T16） | 替代方案：在流程末尾硬编码调用通知和审计；收益：增删订阅者不改借阅流程；代价：同步调用链需注意异常传播 |
| 11 | 业务 | **适配器模式** | 不可修改签名的 `LegacySmsClient.pushText` 与 `NoticeSender.send` 不兼容 | `NoticeSender`、`LegacySmsClient`、`SmsNoticeAdapter`、`NoticeSendException` | `SmsNoticeAdapter.send` 委托 `pushText`，返回 `false` 映射为 `NoticeSendException`；切换渠道零改主流程（T17/T18/L07/L08） | 替代方案：修改第三方类或在监听器写渠道分支；收益：变化严格限制在适配层；代价：多一层转发封装 |

> **关键混淆点辨析**：Bean 的 `SINGLETON`/`PROTOTYPE` 作用域不等同于 GoF Singleton/Prototype 模式（前者是容器级生命周期管理策略）；`BookStatus` 仅作只读标识，真实流转由 `BookState` 多态对象完成而非 `enum + switch`；`MetricsBeanFactory`（装饰器）在同接口外层透明叠加统计职责，而 `JdkProxyFactory`（代理）对任意业务接口提供横切拦截控制。

---

## 二、测试组织与真实执行结果

### 2.1 测试分层与运行命令

测试分为框架核心单元/门禁测试、业务单元测试和端到端集成测试，全部使用 JUnit 5 + 手写可观察记录器/测试替身，不引入 Mockito，不依赖 `System.out.println` 断言：

- **构建与全量验证命令**：`mvn clean verify`（或运行仓库自带的一键脚本 `powershell -ExecutionPolicy Bypass -File .\verify.ps1` / `sh verify.sh`）
- **实测环境**：Windows 11，JDK 25（Maven 编译锁定 `--release 21` 字节码，且在成员 2 本机 JDK 21.0.10 同步验证通过），Maven 3.9.12，JUnit Jupiter 5.11.4，Surefire 3.5.2

### 2.2 全量测试套件真实执行统计（主干提交 `6294e02` 及后续文档同步）

| 模块 | 测试类 | 覆盖编号 / 职责 | 用例数 | 失败 | 错误 | 跳过 | 结果 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| `minispring-core` | `IoCCoreUnitTest` | T01–T08、异常与代理目标分离单测 | 11 | 0 | 0 | 0 | PASS |
| `minispring-core` | `ComponentScannerUnitTest` | `@Component` 目录扫描专项验证 | 3 | 0 | 0 | 0 | PASS |
| `minispring-tests` | `BaselineArchitectureAndContractTest` | 解耦红线、注解元信息、短信签名、状态机 | 5 | 0 | 0 | 0 | PASS |
| `minispring-tests` | `FrameworkCoreAcceptanceTest` | **T01–T08**（容器核心验收） | 12 | 0 | 0 | 0 | PASS |
| `minispring-tests` | `AopMetricsAcceptanceTest` | **T09–T13**（代理、拦截链、装饰器验收） | 6 | 0 | 0 | 0 | PASS |
| `minispring-tests` | `FrameworkExceptionAcceptanceTest` | **E01–E05**（五类补充异常全覆盖） | 5 | 0 | 0 | 0 | PASS |
| `minispring-tests` | `VenueIntegrationAcceptanceTest` | **T14、V01–V02**（场地登记集成） | 3 | 0 | 0 | 0 | PASS |
| `minispring-tests` | `LibraryBusinessAcceptanceTest` | **T15–T17、L08**（图书规则与短信失败适配） | 8 | 0 | 0 | 0 | PASS |
| `minispring-tests` | `LibraryIntegrationAcceptanceTest` | **T18、L01–L07**（图书端到端与渠道切换） | 8 | 0 | 0 | 0 | PASS |
| `minispring-tests` | `AopArchitectureGuardTest` | `aop`/`metrics` 零违禁依赖与 JDK 代理门禁 | 4 | 0 | 0 | 0 | PASS |
| `minispring-tests` | `AopContainerIntegrationTest` | 容器代理暴露与原始目标 `@Destroy` 验证 | 2 | 0 | 0 | 0 | PASS |
| `minispring-tests` | `AopInterceptorChainTest` | 责任链单次调用、异常传播与放行细粒度验证 | 6 | 0 | 0 | 0 | PASS |
| `minispring-tests` | `MetricsDecoratorTest` | 访问统计不变式、防双计数、快照不可变验证 | 7 | 0 | 0 | 0 | PASS |
| **合计** | **13 个测试类** | **T01–T18 + E01–E05 + V01–V02 + L01–L08 + 门禁 + 扫描** | **80** | **0** | **0** | **0** | **BUILD SUCCESS** |

### 2.3 关键业务演示真实输出核对

1. **场地登记演示**（`edu.course.venue.VenueDemo`）：输出回执 `场地已登记:A-801:教学楼 201`，邮件列表仅含小林收到的同内容通知，校内通知列表为空，两次按接口获取为同一 JDK 代理（`true`），轨迹严格为 `[LOG_ENTER, TIMER_START, TARGET, TIMER_END, LOG_EXIT]`。
2. **图书借阅演示（`email` / `sms` 双渠道）**（`demo-library/src/demo/java/edu/course/library/notice/LibraryDemo.java`）：通过 `context.scan("edu.course.library")` 自动发现业务组件并按参数显式注册邮件或短信适配器，输出借期 `14 天`、状态 `BORROWED`、审计次数 `1`、通知内容 `图书已借出:B-001:14`（短信通道记录 `SmsPushRecord[..., succeeded=true]`），归还后状态恢复 `AVAILABLE`。

---

## 三、模型与自动化验证对应关系

| 核心规则 / 不变式 | 所属模型 | 对应验证测试与断言证据 |
| :--- | :--- | :--- |
| 单例创建失败不入缓存、循环依赖路径报告且创建中标记 `finally` 复位 | 计算模型① + 执行模型 | `FrameworkCoreAcceptanceTest#t07_circularDependencyReportsPathAndResetsCreationMarker`、`IoCCoreUnitTest#t08Lifecycle...` |
| 外部 `getBean(Class)` 计 1 次、内部构造器递归解析计 0 次、`total == success + failed` | 计算模型① + 结构模型 | `AopMetricsAcceptanceTest#t12...` / `#t13...`、`MetricsDecoratorTest` |
| 业务异常原样传播（同一实例）且两层拦截器按 `TIMER_END → LOG_EXIT` 退出 | 执行模型 | `AopMetricsAcceptanceTest#t10_runtimeExceptionPropagatesAndFinallyBlocksStillRun`、`AopInterceptorChainTest` |
| 对 `BORROWED`/`MAINTENANCE` 借阅拒绝后状态、记录数、事件监听器计数全部零变化 | 计算模型② | `LibraryBusinessAcceptanceTest#t15_rejectsBorrowedAndMaintenanceBookWithoutSideEffects`、`#t16_failurePublishesNoEvent` |
| `minispring-core` 不依赖任何业务包或 Spring/Guice，接入双业务与短信适配时核心零修改 | 结构模型 | `BaselineArchitectureAndContractTest#coreModuleMustNotImportDemoOrForbiddenFrameworks`、`AopArchitectureGuardTest`、`LibraryIntegrationAcceptanceTest`（T18） |

---

## 四、AI 辅助开发说明

1. **工具与协作方式**：全组 5 名成员均使用 AI Coding Agent（包括 Antigravity、Claude Code、Codex 等）协作开发。为避免多 Agent 脑补漂移与过度设计，项目首日即在仓库根目录提交了机器可读规范 `AGENTS.md`、多模块冻结接口契约以及独立的 T01–T18 验收测试靶场，让所有成员的 AI 在同一套契约与 `mvn clean verify` 自动化门禁下并行迭代。
2. **代表性设计与人工纠偏决策**：
   - **修正第三方组件多构造器冲突**：最初为方便测试 `LegacySmsClient` 失败分支设计了两个 `public` 构造器，人工复核任务书“Bean 必须恰好只有一个 `public` 构造器”规则后，立刻改为私有构造器 + `public static failingClient()` 工厂方法，既不改公开签名又完全兼容容器注入。
   - **拦截器与测试编号核对**：成员 2 首版文档中将自测用例编号（T10/T11）与任务书略有错位，成员 1 在 PR #1 交叉红队审查中发现后，通过 PR #4 与 5 号验收测试编号完全对齐。
   - **十一处模式表查漏补缺**：成员 5 初稿 `06-patterns-and-tests.md` 中误将 `SingletonScope`/`PrototypeScope` 拆为两项而遗漏了业务层“状态模式”，在文档总装审查时及时核对任务书第 5 节并修正，确保 11 处模式与源码 100% 对应。
3. **核对 AI 输出的方法**：所有 AI 生成的代码必须通过“单模块自测 → 独立验收测试 `mvn clean verify` → 交叉红队成员对照 `AGENTS.md` 人工逐文件审查 PR → 真实运行 Demo 核对输出”四道关口；文档中每一处类名、方法名、测试数量与运行输出均以仓库真实代码和 Surefire XML 报告为准，绝不采信未实跑的结论。
