# MiniSpring 5 人小组 AI-Native 分工指令书

> **使用方式**：克隆仓库后，请先阅读 `AGENTS.md`，并在你的 AI 编程工具（Cursor / Antigravity / Claude Code / Codex 等）第一条指令中声明：**“请先完整阅读根目录 `AGENTS.md` 和 `TASKS.md` 中我的分工，严格遵守冻结接口和红线约束。”**

---

## 0. 开工前全员统一动作（5 分钟）

1. 确认本地环境为 **JDK 21+** 且已安装 **Maven 3.9+**，克隆仓库后先运行：
   ```bash
   mvn clean verify
   ```
   确保基线全绿（当前包含多模块编译检查 + `BaselineSmokeTest` 架构解耦基线测试）。
2. 切出你自己的开发分支（不要在 `main` 上直接提交）。
3. 严禁修改其他成员包下的代码；若确需调整公共契约，先在群里找 **1 号（组长）** 同步更新 `main`。

---

## 1. 五人详细分工与红队审查表

### 成员 1（组长）：IoC 内核 + 契约架构 + 选做自动扫描
- **开发分支**：`feat/ioc-core`
- **代码所有权**：
  - `minispring-core/src/main/java/edu/course/minispring/core/`
  - 实现 `SingletonScope`、`PrototypeScope`（策略模式）
  - 实现 `ReflectiveBeanCreator`（工厂思想：单 `public` 构造器校验、参数按类型/`@Qualifier` 解析、循环依赖检测与 `try-finally` 复位）
  - 完善 `DefaultBeanFactory`（整合注册表、Scope、创建、`@Init` 回调、原始目标与代理对象分离存储、逆序 `@Destroy` 与异常隔离）
  - 完善 `MiniApplicationContext` 装配与 `scan(...)` 接入
  - 实现 `DirectoryComponentScanner`（进阶选做：扫描编译输出目录 `.class`，识别 `@Component`，统一走 `BeanDefinitionRegistry`，绝不直接 `new`）
- **负责验收用例**：**T01–T08** + 异常测试（重复注册、缺失 Bean、多构造器、关闭后获取）+ 自动扫描测试
- **负责文档素材（提交到 `docs/`）**：
  - `docs/02-ioc-core.md`（问题模型、计算模型例① Bean 获取规则、框架层设计决策记录）
  - **图2**：框架核心结构模型图（Mermaid/PlantUML）
  - **图3**：Bean 创建与依赖注入时序图
- **交叉红队任务**：审查 **成员 2** 的 PR（重点检查代理与原始目标是否分离、按实现类取代理是否报错、`MetricsBeanFactory` 是否误统计递归/重复计数）。

---

### 成员 2：AOP 代理 + 拦截器链 + 访问统计装饰器 + 架构门禁
- **开发分支**：`feat/aop-metrics`
- **代码所有权**：
  - `minispring-core/src/main/java/edu/course/minispring/aop/`
  - `minispring-core/src/main/java/edu/course/minispring/metrics/`
  - 实现 `DefaultMethodInvocation`、`LoggingInterceptor`（外层）、`TimingInterceptor`（内层，含异常原样传播 + `finally` 退出）
  - 实现 `JdkProxyFactory`（检查接口要求、无接口抛 `AopProxyException`、识别实现类方法 `@Monitored`、每次调用新建 `MethodInvocation`、通过 `InvocationRecorder` 记录可断言轨迹）
  - 实现 `MetricsBeanFactory`（装饰 `BeanFactory`，统计 `total/success/failed`，对外 `getBean(String)` 与 `getBean(Class<T>)` 各计一次、内部递归不计数、不吞异常）
  - 在 `minispring-tests` 补充自动化**架构守护测试**（校验 `minispring-core` 零依赖业务包/Spring、所有注解带 `RUNTIME`）
- **负责验收用例**：**T09–T13** + 异常测试（无接口标注 `@Monitored`）
- **负责文档素材（提交到 `docs/`）**：
  - `docs/03-aop-metrics.md`（执行模型 AOP 链路与异常退出、代理与装饰器辨析、拦截器链与责任链关系）
  - **图4**：AOP 与业务调用时序图（含正常返回与异常传播路径）
- **交叉红队任务**：审查 **成员 1** 的 PR（用 AI 编写刁钻故障用例：创建失败不入单例缓存、循环依赖复位后再次创建成功、部分 `@Destroy` 抛异常仍继续逆序清理）。

---

### 成员 3：场地登记 (`demo-venue`) + 第三方短信适配 + `README.md`
- **开发分支**：`feat/demo-venue-sms`
- **代码所有权**：
  - `demo-venue/src/main/java/edu/course/venue/`
  - `demo-library/src/main/java/edu/course/library/notice/`
  - 根目录 `README.md`
  - 参考课程第 8、9 次实验，完全去 Spring 化实现 `VenueService`（`reserve` 标注 `@Monitored`，构造器使用 `@Qualifier("emailNotice")`）、`VenueStore`、`CampusNoticeSender`、`EmailNoticeSender` 及可断言通知记录器
  - 在 `edu.course.library.notice` 中基于冻结的 `LegacySmsClient`（**绝不修改其签名**）实现 `SmsNoticeAdapter implements NoticeSender`（返回 `false` 抛出明确 `NoticeSendException`）及 `EmailNoticeSender`
  - 编写两个业务的可执行演示入口类（并在 `README.md` 写明准确运行命令、环境要求与已知限制）
- **负责验收用例**：**T14、T17** + 业务情境 **V01–V02、L07–L08**
- **负责文档素材（提交到 `docs/`）**：
  - `docs/04-demo-venue-and-adapter.md`（场地登记需求与实现、短信适配设计证据与可替换性验证）
  - **图1**：模块结构与依赖方向图（明确标注不可逆依赖边界）
- **交叉红队任务**：审查 **成员 4** 的 PR（核查是否误引入任务书禁止的多余功能、切换通知渠道是否零修改借阅主流程和监听器、失败操作是否零事件/零状态修改）。

---

### 成员 4：图书借阅 (`demo-library`) 领域模型与四大设计模式
- **开发分支**：`feat/demo-library`
- **代码所有权**：
  - `demo-library/src/main/java/edu/course/library/`（除 `notice/` 子包外全部）
  - 参考课程第 3、4 次实验，严格按规则 **B01–B07** 重构实现：
    - 策略模式：`BorrowPolicy`、`StudentBorrowPolicy`（14天）、`TeacherBorrowPolicy`（30天）、`BorrowPolicyRouter`
    - 状态模式：`Book`、`BookState`、`AvailableState`、`BorrowedState`、`MaintenanceState`
    - 模板方法模式：`AbstractBorrowWorkflow` + 至少一个真实覆盖扩展步骤的具体子类（如 `StandardBorrowWorkflow`）
    - 观察者模式：`BorrowSucceededEvent`、`BorrowEventListener`、`BorrowEventPublisher`、`NoticeListener`（依赖成员 3 冻结的 `NoticeSender`）、`AuditListener`
    - 业务入口：`LibraryService implements LibraryOperations`（对借阅方法标注 `@Monitored`，由 MiniSpring 装配管理）
- **负责验收用例**：**T15、T16** + 业务情境 **L01–L06**
- **负责文档素材（提交到 `docs/`）**：
  - `docs/05-demo-library.md`（图书借阅需求、B01–B07 规则表、计算模型例②状态转换表与不变式、业务层设计决策记录）
- **交叉红队任务**：审查 **成员 3** 的 PR（核查 `LegacySmsClient` 签名未改、场地回执字符串精确匹配 `"场地已登记:活动编号:场地名称"`、通知内容与回执完全一致）。

---

### 成员 5：测试预言机 (`minispring-tests`) + 文档自动总装 + 打包验收
- **开发分支**：`feat/tests-docs`
- **代码所有权**：
  - `minispring-tests/src/test/java/`
  - `docs/` 总装与打包脚本
  - **第一优先级（Day 1）**：基于当前冻结接口，编写完整严谨的 **T01–T18** + **5 项补充异常测试** + 最小隔离测试 Bean 夹具，作为全组开发的唯一真理标尺（开发方不得私自降低测试断言）
  - **第二优先级（Day 4–5）**：搭建自动化文档与打包流水线，收集全员 `docs/*.md`、四张高清图、真实 `mvn clean verify` Surefire 报告、11 处设计模式矩阵、AI 辅助开发说明及全员个人总结/贡献比例，生成严格套用武大计院封面的 `MiniSpring项目设计文档.docx`
  - 编写并验证最终交付打包（`小组名_MiniSpring.zip` 内恰好 2 个文件：`MiniSpring项目设计文档.docx` + 洁净 `MiniSpring源代码.zip`）
- **负责验收用例**：**T18** 及全套 **T01–T18 + 异常测试** 回归验收
- **交叉红队任务**：全项目**代码-文档一致性终审**（确保文档中所有类名、方法名、测试编号、日志输出 100% 源自真实代码与运行记录）。

---

## 2. 推荐推进节奏（7 天闭环）

| 阶段 | 时间 | 目标与里程碑 |
|---|---|---|
| **Day 1** | 第 1 天 | 组长推送基底到 GitHub；全员环境配齐 JDK 21 + Maven；**5 号先提交 T01–T18 测试骨架** |
| **Day 2–3** | 第 2–3 天 | 1、2、3、4 号各自驱动 AI 并行开发 → 交叉红队审查 → 合入 `main` 实现 **`mvn clean verify` 全绿** |
| **Day 4–5** | 第 4–5 天 | 交叉红队补齐破坏性边界测试；全员提交 `docs/*.md` 与图源码；5 号自动总装 `MiniSpring项目设计文档.docx` 并视觉检查排版 |
| **Day 6–7** | 第 6–7 天 | 跨机解压验包实跑 `mvn clean verify`；**用 AI 模拟答辩老师逐人高压拷问**，确保 5 人均能讲透机制与四模型 |
