# AGENTS.md — MiniSpring 项目全组 AI 最高行为准则

> **强制阅读**：本项目由 5 名成员协同各自 AI Coding Agent 开发。任何 AI 在修改代码、编写测试或生成文档前，必须完整遵守本文件所有约束。违反以下“红线”的代码一律拒绝合入 `main`。

---

## 1. 绝对红线（零容忍）

1. **禁止现成容器依赖**：`minispring-core` 及其所有子模块严禁引入 Spring Framework、Spring Boot、Guice、AspectJ、CGLIB、Lombok 等外部 IoC/AOP/字节码增强库，严禁复制 Spring 核心源码。
2. **100% 框架与业务解耦**：
   - `minispring-core` 严禁 `import` 任何 `edu.course.venue.*` 或 `edu.course.library.*` 类。
   - `demo-venue` 与 `demo-library` 之间严禁互相依赖，二者均只能依赖 `minispring-core`。
   - `minispring-tests` 依赖全部三个模块，集中存放独立测试与集成验证。
3. **技术环境锁定**：JDK 21（`maven.compiler.release=21`）、Maven、JUnit 5（`5.11.4`）。严禁降级 JDK 版本。
4. **严禁擅自扩大范围（反 AI 过度设计）**：
   - DI：**仅支持**恰好一个 `public` 构造器及构造器参数注入；**不做**字段注入、Setter 注入、集合注入、值类型/可选依赖注入。
   - 作用域：**仅支持** `SINGLETON` 与 `PROTOTYPE`，仅需单线程正确性；不引入复杂并发锁。
   - 生命周期：**仅支持** `@Init` 与 `@Destroy`；**不做** `BeanPostProcessor` 体系。
   - AOP：**仅支持**基于接口的 JDK 动态代理 + 固定顺序（日志外层 → 计时内层）拦截器；**不做** CGLIB、切点表达式、事务、自调用增强。
   - 业务：**仅内存实现**；不做前端、数据库、登录、HTTP API、真实邮件/短信、预约、罚款、库存调拨、日期计算。
5. **严禁修改冻结契约与第三方类签名**：
   - 严禁未经组长（1 号）同意擅自改动已冻结的接口签名、包名、注解定义或异常类继承体系。
   - 严禁修改 `edu.course.library.notice.LegacySmsClient` 的类声明（`public final class`）与公开方法签名（`public boolean pushText(String phone, String text)`）。
6. **严禁伪造测试结果或放水断言**：
   - 严禁为了通过构建而弱化、跳过（`@Disabled`）或删除验收测试。
   - 测试验证必须使用断言记录器或可观察替身（如 `InvocationRecorder`），不得仅靠 `System.out.println()`。

---

## 2. 模块与包结构规范（严禁跨区越界修改）

```text
minispring-project/
├── minispring-core/
│   └── edu.course.minispring
│       ├── annotation/       # 冻结：@Qualifier, @Init, @Destroy, @Monitored, @Component
│       ├── core/             # 1号负责：BeanDefinition, Registry, DefaultBeanFactory, Scope实现, Context, Scanner
│       ├── core/exception/   # 冻结：统一异常体系
│       ├── aop/              # 2号负责：JdkProxyFactory, MethodInvocation实现, LoggingInterceptor, TimingInterceptor
│       └── metrics/          # 2号负责：MetricsBeanFactory 装饰器
├── demo-venue/
│   └── edu.course.venue      # 3号负责：VenueOperations, VenueService, VenueStore, NoticeSender实现, Demo入口
├── demo-library/
│   ├── edu.course.library.notice    # 3号负责：NoticeSender, EmailNoticeSender, LegacySmsClient, SmsNoticeAdapter
│   └── edu.course.library           # 4号负责：Book, BookState实现, BorrowPolicy实现, AbstractBorrowWorkflow, Event/Listener, LibraryService
├── minispring-tests/
│   └── edu.course.minispring.tests  # 5号统筹：T01–T18 验收测试、补充异常测试、架构解耦守护测试
└── docs/                            # 全员按分工提交 Markdown 与 Mermaid/PlantUML 图源码，5号总装 DOCX
```

---

## 3. 核心语义硬规范（防止 AI 常见 Bug）

### 3.1 容器状态与注册查找（T01–T08）
- 状态流转：`NEW` → `start()` → `RUNNING` → `close()` → `CLOSED`。
- 仅 `NEW` 状态允许 `register(...)` 和 `scan(...)`；重复注册同名 Bean 立即抛 `BeanDefinitionException`，**不得覆盖**。
- 仅 `RUNNING` 状态允许对外 `getBean(...)`；`NEW` 或 `CLOSED` 状态调用 `getBean(...)` 抛 `ContainerStateException`。
- **按需创建**：`start()` 时不预创建全部单例，首次获取或依赖解析时才创建。
- 查找：零候选抛 `NoSuchBeanDefinitionException`；多候选且无 `@Qualifier` 抛 `NoUniqueBeanDefinitionException`；`@Qualifier` 指定名称存在但类型不兼容须明确抛异常。
- 构造器：必须具体类（非接口/抽象类）且恰好一个 `public` 构造器，否则抛 `BeanCreationException`。
- 循环依赖：检测 `A -> B -> A` 并抛 `CircularDependencyException`（错误信息包含完整路径），**必须使用 `try-finally` 复位创建中标记**；创建/初始化失败的对象**绝不能进入单例缓存**。
- 生命周期：每个目标实例最多一次 `@Init`；`close()` **幂等**（重复调用只清理一次），按**成功初始化顺序的逆序**调用所有单例**原始目标对象**的 `@Destroy`，某一个销毁抛异常后仍须继续清理其余单例并汇总上报错误；`PROTOTYPE` 不由容器销毁。

### 3.2 JDK 动态代理与拦截器链（T09–T11）
- 仅实现了接口的类支持 `@Monitored`；类有 `@Monitored` 方法但未实现接口时抛 `AopProxyException`。
- `@Monitored` 标注在实现类 `public` 方法上；通过接口方法映射对应实现类方法判断是否增强；未标注方法直接放行，不触发拦截器。
- 固定拦截器顺序：`LoggingInterceptor`（外层） → `TimingInterceptor`（内层） → 目标方法。
- 正常轨迹：`log-enter` → `timer-start` → `target` → `timer-end` → `log-exit`。
- 异常语义：业务方法抛出运行时异常时**原样向调用方传播**，且两层拦截器的退出/计时逻辑必须通过 `finally` 执行。
- 每次代理调用新建 `MethodInvocation` 实例，`proceed()` 顺序推进，目标方法只执行一次。
- **目标与代理分离**：容器同时保存单例原始目标（用于 `@Destroy`）与对外代理对象（用于缓存、返回、注入）；按具体实现类请求已代理 Bean 时抛出明确异常（`BeanCreationException` / 类型不兼容异常）。

### 3.3 `MetricsBeanFactory` 装饰器（T12–T13）
- 以组合方式包装 `BeanFactory`；对外 `getBean(String)` 与 `getBean(Class<T>)` 各计 1 次，满足 `totalRequests == successfulRequests + failedRequests`。
- **严禁重复计数**：`getBean(Class<T>)` 委托内部查找时不得再次经过装饰器。
- **严禁统计内部递归**：构造器依赖解析直接走内部 `DefaultBeanFactory`，不得计入对外统计。
- 不吞异常，不改变作用域与代理语义；`getBeanAccessStats()` 返回不可变 `BeanAccessStats`。

### 3.4 两个业务系统必达规则（T14–T18）
- **场地登记 (`demo-venue`)**：`reserve(activityId, room, leader)` 按“保存 `activityId:room` → 生成 `场地已登记:activityId:room` → 通知 `leader` 相同内容 → 返回回执”执行；标注 `@Monitored`，构造器使用 `@Qualifier("emailNotice")`。
- **图书借阅 (`demo-library`)**：
  - B01：`STUDENT` 14天，`TEACHER` 30天（策略模式）。
  - B02–B05：状态 `AVAILABLE` / `BORROWED` / `MAINTENANCE`（真正的状态模式，不得用枚举+switch代替）；仅 `AVAILABLE` 可借，借后变 `BORROWED` 并增记录；对 `BORROWED`/`MAINTENANCE` 借阅拒绝且状态和记录不变；仅 `BORROWED` 可还，还后恢复 `AVAILABLE`。
  - B06：仅借阅成功时同步发布一次 `BorrowSucceededEvent`，通知和审计监听器各收一次；失败绝不发布。
  - B07 & 短信适配：`LibraryOperations` 对外接口经 MiniSpring 增强；`SmsNoticeAdapter` 组合 `LegacySmsClient`，`pushText` 返回 `false` 时抛明确通知异常；切换邮件/短信渠道**不得修改**借阅主流程和通知监听器主体逻辑。

---

## 4. 必须落地的 11 处设计模式证据（防伪模式自查）

| # | 层次 | 模式 | 关键落地类/接口 | 严禁混淆的伪实现 |
|---|---|---|---|---|
| 1 | 框架 | 工厂思想 | `BeanCreator` / 反射实例化器 | 写死具体 demo 类 `new` |
| 2 | 框架 | 策略模式 | `Scope` + `SingletonScope` / `PrototypeScope` | 在工厂里用 `if/else` 硬编码全部作用域逻辑 |
| 3 | 框架 | 外观模式 | `MiniApplicationContext` | 要求外部手动拼装多个内部组件 |
| 4 | 框架 | 代理模式 | `JdkProxyFactory` + JDK `Proxy` | 静态写死代理类 |
| 5 | 框架 | 责任链模式 | `MethodInterceptor` + `MethodInvocation.proceed()` | 硬编码按顺序调两个函数 |
| 6 | 框架 | 装饰器模式 | `MetricsBeanFactory` 包装 `BeanFactory` | 直接把统计字段塞进 `DefaultBeanFactory` |
| 7 | 业务 | 策略模式 | `BorrowPolicy` + `StudentBorrowPolicy` / `TeacherBorrowPolicy` | 在服务类里 `if (STUDENT) 14 else 30` |
| 8 | 业务 | 状态模式 | `BookState` + 3个状态实现类 | 仅用枚举 + `switch` |
| 9 | 业务 | 模板方法模式 | `AbstractBorrowWorkflow` + 至少1个真实覆盖钩子步骤的子类 | 只有固定流程无真实扩展点 |
| 10 | 业务 | 观察者模式 | `BorrowEventPublisher` + `NoticeListener` / `AuditListener` | 借阅流程里直接硬编码调通知和审计 |
| 11 | 业务 | 适配器模式 | `SmsNoticeAdapter` 组合 `LegacySmsClient` | 修改 `LegacySmsClient` 方法签名 |

---

## 5. Git 与 PR 验收流

1. **分支命名**：每人只在自己分支开发，严禁直接 push `main`：
   - 1号：`feat/ioc-core`
   - 2号：`feat/aop-metrics`
   - 3号：`feat/demo-venue-sms`
   - 4号：`feat/demo-library`
   - 5号：`feat/tests-docs`
2. **PR 合并前必跑**：
   ```bash
   mvn clean verify
   ```
3. **交叉红队 Review**：PR 必须经过对应红队队友（及其 AI）对照本文件第 1–4 节审查通过后，由组长合入 `main`。
