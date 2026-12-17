# 团队分工、贡献比例与个人总结

> **填写提示（提交前请 5 人最终确认）**：以下成员 1（蔡以威）与成员 5（张贺铭）信息已按 Git 实名提交记录核对；成员 2、3、4 姓名/学号占位符及最终贡献比例请全组核对同意后在 Word 封面与本节确认。

## 一、成员任务分工与贡献比例

| 编号 | 成员（学号 / Git 标识） | 核心负责模块与代码交付 | 设计模式 / 测试 / 文档负责 | 交叉红队审查任务 | 贡献比例（待全员确认） |
| :--- | :--- | :--- | :--- | :--- | :---: |
| 成员 1（组长） | 蔡以威（2024302111375） | 制定 `AGENTS.md`/`TASKS.md` 与 Maven 多模块冻结契约；实现 `minispring-core` IoC 内核（`DefaultBeanFactory`、`SingletonScope`/`PrototypeScope`、`ReflectiveBeanCreator`、`LifecycleManager`、`MiniApplicationContext`）与进阶 `@Component` 目录扫描器（`DirectoryComponentScanner`）；主导主干合龙与最终交付整合 | 工厂思想、框架策略模式、外观模式；14 个核心与扫描单测；图 2、图 3 与 `02-ioc-core.md` | 红队审查成员 2 PR #1 并完成 `JdkProxyFactory` 默认合龙 | 20% |
| 成员 2 | 郑淇睿（2024302111374，`xzxl153663`） | 实现 `minispring-core` AOP 代理与拦截器链（`JdkProxyFactory`、`DefaultMethodInvocation`、`LoggingInterceptor`、`TimingInterceptor`）、访问统计装饰器（`MetricsBeanFactory`）与架构守护测试 | 代理模式、责任链模式、装饰器模式；19 个 AOP/统计/门禁测试；图 4 与 `03-aop-metrics.md` | 红队审查 IoC 内核并补充对抗用例 `IocRedTeamAdversarialTest`（`docs/reviews/02-ioc-redteam-member2.md`）；完成 PR #4 文档与测试编号对齐 | 20% |
| 成员 3 | [成员3姓名]（[学号待填]，`lcy-xiaolin`） | 实现 `demo-venue` 场地登记系统（`VenueService`、`VenueStore`、`EmailNoticeSender`、`CampusNoticeSender`）、`demo-library` 通知与第三方短信适配层（`SmsNoticeAdapter`、`EmailNoticeSender`、`NoticeSendException`）、双业务演示入口（`VenueDemo`/`LibraryDemo`）与 `README.md` | 适配器模式；验证 V01–V02、T14、T17、L07–L08；图 1 与 `04-demo-venue-and-adapter.md` | 核对 `demo-library` 通知渠道切换零修改与模块边界 | 20% |
| 成员 4 | [成员4姓名]（2024302111423，`elricklee`） | 实现 `demo-library` 图书借阅领域模型与全部四大业务模式（`Book` + 3 个 `BookState` 状态类、`BorrowPolicy` 策略族、`AbstractBorrowWorkflow`/`StandardBorrowWorkflow` 模板方法、`BorrowEventPublisher`/`NoticeListener`/`AuditListener` 观察者、`LibraryService`） | 业务策略、状态、模板方法、观察者 4 处模式；B01–B07 规则与计算模型②；`05-demo-library.md` | 核对 `demo-venue` 与短信适配签名及业务边界 | 20% |
| 成员 5 | 张贺铭（2024302111410） | 搭建 `minispring-tests` 独立验收测试预言机（T01–T18、E01–E05、V01–V02、L01–L08 共 42 个核心验收用例 + 装配夹具 `LibraryRuntime` 与手写测试替身）、编写 `verify.ps1`/`verify.sh` 一键验证脚本 | 全局测试公正性与 T18 集成验收；`06-patterns-and-tests.md` | 核对全项目代码与文档一致性 | 20% |

---

## 二、个人设计实现总结与体会

### 成员 1：蔡以威（2024302111375）
作为小组长与 IoC 内核负责人，我在本项目中最大的工程体会是**“契约先行、边界清晰比埋头写代码更重要”**。项目启动第一天，我没有急于让 AI 直接生成整套代码，而是先把任务书中的所有硬性约束编译成根目录 `AGENTS.md`，冻结了 `MiniApplicationContext`、`BeanFactory`、`ProxyFactory`、五个自定义注解以及统一异常体系，使 5 名组员和各自的 AI Agent 能在独立模块中并行开发而几乎零冲突。在实现 `DefaultBeanFactory` 时，最有价值的设计点是显式分离了“原始目标对象”与“对外暴露对象（代理）”，并用 `try-finally` 严格保证循环依赖检测路径复位以及失败单例绝不入缓存；同时通过让 `DirectoryComponentScanner` 与显式 `register(...)` 共享同一个 `BeanDefinitionRegistry`，真正理解了 Spring 中“发现/注册”与“创建/管理”解耦的架构意义。

### 成员 2：郑淇睿（2024302111374）
在实现 `minispring-core` 的 AOP 代理层与 `MetricsBeanFactory` 装饰器过程中，我深入区分了**代理模式、责任链模式与装饰器模式**在结构相似背后的不同设计意图：JDK 动态代理通过实现业务接口对 `@Monitored` 方法实现零侵入拦截，拦截器链通过 `DefaultMethodInvocation.proceed()` 的递归栈自然保证“日志外层、计时内层”以及 `finally` 异常退出顺序，而 `MetricsBeanFactory` 在 `BeanFactory` 同接口外层透明包裹统计职责，不干扰内部递归依赖解析与作用域语义。通过编写自动化架构门禁测试并在 PR Review 中与组员互相核对编号与异常传播细节，体会到了工程化测试对守住框架边界的价值。

### 成员 3：[成员3姓名]（[学号待填]）
在完成 `demo-venue` 去 Spring 化改造与 `SmsNoticeAdapter` 第三方短信适配的过程中，我最直观的收获是看到了**依赖倒置与适配器模式**带来的真实隔离效果：`VenueService` 仅依赖 `NoticeSender` 接口并通过 `@Qualifier("emailNotice")` 精准消除多候选歧义；在图书借阅模块中，`SmsNoticeAdapter` 将不可修改的 `LegacySmsClient.pushText` 布尔返回值适配为统一的 `NoticeSender.send` 与明确的 `NoticeSendException`，使得 `LibraryDemo` 切换邮件和短信渠道时无需改动一行借阅主流程或监听器代码。同时编写可复现的 `README.md` 与双业务演示入口，也让我理解了“让他人拿到源码能一键构建并验证”的工程交付标准。

### 成员 4：[成员4姓名]（2024302111423）
在重构 `demo-library` 图书借阅系统的过程中，我对照课程第 3 次实验进行了严格裁剪与模式落地：坚决避免了“枚举 + switch”的伪状态实现，让 `Book` 将借还动作委托给 `AvailableState`、`BorrowedState`、`MaintenanceState` 三个状态对象，由状态迁移先后顺序天然保证了“失败零副作用”的不变式；将借阅主干固化在 `AbstractBorrowWorkflow.execute` 模板方法中，由 `StandardBorrowWorkflow` 提供真实扩展钩子，并在提交成功后才通过 `BorrowEventPublisher` 同步广播事件给通知与审计监听器。整个过程让我深刻理解了设计模式不是背诵名称，而是把每个真实变化点精准隔离到最合适的结构中。

### 成员 5：张贺铭（2024302111410）
作为测试架构与验证流水线负责人，我在业务代码尚未编写之前就依据任务书和冻结契约完成了覆盖 T01–T18、E01–E05 与 V/L 业务情境的 42 个验收测试以及手写测试替身，真正实践了**“测试先行（Spec-to-Test）”**的开发范式。不使用 Mockito、全部用可观察记录器和内存目录进行断言，让框架核心问题与业务规则问题清晰分离；配合 `verify.ps1`/`verify.sh` 一键汇总 Surefire XML 报告，确保每一次代码合并都有客观、可复现的验证依据，最终见证全组 80 个测试用例从“预期全红”一路推进到“100% 全绿”。
