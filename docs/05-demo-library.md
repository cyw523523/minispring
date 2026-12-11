# MiniSpring 图书借阅业务设计与四模型说明（成员 4）

> 本文档以 `AGENTS.md` 第 3.4 节的 B01–B07 冻结规则与 `demo-library` 下的冻结契约为依据，
> 契约形态由成员 5 的验收夹具
> `minispring-tests/src/test/java/edu/course/minispring/tests/support/LibraryRuntime.java`
> （T15、T16、T18 与业务情境 L01–L08）钉死。本文只描述**已实现**的类与可观察行为，不复述测试断言细节。

---

## 1. 需求与边界

### 1.1 业务需求（简化图书借阅）

`demo-library` 是一个**纯内存**的图书借阅系统，对外只暴露 `LibraryOperations` 四个操作：

| 操作 | 语义 |
| :--- | :--- |
| `int borrowBook(String borrowerId, ReaderType readerType, String bookId)` | 借书，返回本次可借天数；状态非法时抛出 `BorrowRejectedException` |
| `void returnBook(String bookId)` | 还书；仅 `BORROWED` 可归还并恢复 `AVAILABLE` |
| `BookStatus getBookStatus(String bookId)` | 查询图书当前状态 |
| `int getBorrowRecordCount()` | 查询**成功**借阅累计次数 |

### 1.2 冻结规则 B01–B07 与落地位置

| 编号 | 规则原文要点 | 落地类 / 机制 |
| :--- | :--- | :--- |
| **B01** | `STUDENT` 借 14 天、`TEACHER` 借 30 天，按身份选择规则 | 策略模式：`BorrowPolicy` + `StudentBorrowPolicy`(14) + `TeacherBorrowPolicy`(30) + `BorrowPolicyRouter` |
| **B02** | 状态集合 `AVAILABLE` / `BORROWED` / `MAINTENANCE`，**必须是真正的状态模式，不得用枚举 + switch 代替** | `BookState` 接口 + `BaseBookState` + `AvailableState` / `BorrowedState` / `MaintenanceState`；`Book` 作为状态上下文持有当前 `BookState` |
| **B03** | 仅 `AVAILABLE` 可借；借出后变 `BORROWED` 且借阅记录 +1 | `AvailableState.onBorrow(...)` 完成迁移，`AbstractBorrowWorkflow.execute` 在迁移成功后写入 `BorrowRecordStore` |
| **B04** | 对 `BORROWED` / `MAINTENANCE` 借阅必须拒绝，且**状态与记录都不变** | `BaseBookState` 的默认拒绝实现抛出 `BorrowRejectedException`；拒绝发生在写记录与发事件之前，因此零副作用 |
| **B05** | 仅 `BORROWED` 可还，还后恢复 `AVAILABLE` | `BorrowedState.onReturn(...)` 迁移到 `AvailableState`；其余两个状态归还抛 `BorrowRejectedException` |
| **B06** | 仅借阅**成功**时同步发布一次 `BorrowSucceededEvent`，通知与审计监听器各收到一次；失败绝不发布 | `AbstractBorrowWorkflow` 在提交成功后才调用 `publish(...)`；`BorrowEventPublisher` 同步逐个派发 |
| **B07** | `LibraryOperations` 对外接口经 MiniSpring 增强；`SmsNoticeAdapter` 组合 `LegacySmsClient`；**切换邮件/短信渠道不得修改借阅主流程与通知监听器主体逻辑** | `LibraryService` 的 `borrowBook` / `returnBook` 标注 `@Monitored`；`NoticeListener` 只依赖 `edu.course.library.notice.NoticeSender` 接口 |

### 1.3 明确不做（反 AI 过度设计）

不做前端、数据库、登录、HTTP API、真实邮件/短信、预约、罚款、库存调拨、日期计算、并发控制。
借阅天数只作为整数返回，不计算真实到期日。

---

## 2. 包结构、类职责与装配契约

```text
demo-library/src/main/java/edu/course/library/
├── BookStatus.java              # 冻结：状态枚举标识
├── LibraryOperations.java       # 冻结：对外业务接口
├── ReaderType.java              # 冻结：身份枚举
├── Book.java                    # 状态模式 Context（领域对象，非 Bean）
├── BookCatalog.java             # 图书目录抽象（add / find）
├── BookStore.java               # 图书目录内存实现（@Component）
├── BorrowPolicyRouter.java      # 身份 -> 策略 路由（@Component，无参构造）
├── BorrowEventPublisher.java    # 观察者：同步发布器（addListener / publish）
├── NoticeListener.java          # 观察者一：发通知（依赖冻结 NoticeSender）
├── AuditListener.java           # 观察者二：写审计流水（getAuditCount）
├── BorrowRecord.java            # 成功借阅记录（不可变 record）
├── BorrowRecordStore.java       # 成功借阅记录仓储（@Component）
├── StandardBorrowWorkflow.java  # 模板方法具体子类（覆写扩展钩子）
├── LibraryService.java          # 业务入口 implements LibraryOperations（@Monitored）
├── BorrowRejectedException.java # 借阅/归还规则被拒绝（extends IllegalStateException）
├── BookNotFoundException.java   # 未知图书编号（extends IllegalArgumentException）
├── notice/                      # 成员 3 所有权：NoticeSender / LegacySmsClient / SmsNoticeAdapter（成员 4 只读引用）
├── state/                       # 状态模式
│   ├── BookState.java           #   状态接口（status / onBorrow / onReturn）
│   ├── BaseBookState.java       #   共享基类：默认拒绝 + 统一消息
│   ├── AvailableState.java      #   可借：唯一允许借出
│   ├── BorrowedState.java       #   已借出：允许归还
│   └── MaintenanceState.java    #   维修：借还均拒绝（不覆写任何动作）
├── strategy/                    # 策略模式
│   ├── BorrowPolicy.java        #   借期策略接口
│   ├── StudentBorrowPolicy.java #   14 天
│   └── TeacherBorrowPolicy.java #   30 天
├── template/                    # 模板方法模式
│   └── AbstractBorrowWorkflow.java  # 抽象骨架（public final execute）
└── event/                       # 观察者模式：事件与监听器契约
    ├── BorrowSucceededEvent.java    # 事件（不可变 record）
    └── BorrowEventListener.java     # 监听器接口
```

根包只保留**成员 5 验收夹具 import 的公共类型**与业务门面，设计模式实现细节按模式归入 `state/` `strategy/`
`template/` `event/` 四个子包；`Book`、`BookStore`、`BorrowEventPublisher`、`NoticeListener`、`AuditListener`、
`BorrowPolicyRouter`、`BorrowRecordStore`、`StandardBorrowWorkflow`、`LibraryService` 因被夹具直接 import，**必须留在根包**。

### 2.1 容器装配契约（受成员 1 的 IoC 核心约束）

IoC 核心**只支持恰好一个 `public` 构造器 + 构造器参数注入**，按类型查找时**多候选且无 `@Qualifier` 直接抛
`NoUniqueBeanDefinitionException`**，且**拒绝注入值类型与 `String`**。本模块的落实方式：

| 约束 | 落实方式 |
| :--- | :--- |
| 每个 Bean 恰好一个 `public` 构造器 | 全部 Bean 类只保留一个 `public` 构造器；`BorrowPolicyRouter` 的二参构造为包私有；`Book` 不注册为 Bean，其状态切换入口 `transitionTo` 为**私有**方法 |
| 不注入值类型 / `String` | 14 / 30 天写成策略类内部常量；`Book` 的书号与书名由调用方直接 `new`，不经容器 |
| 按类型唯一解析 | 每个构造器参数类型在容器中恰有 1 个候选 Bean（见 §2.2）；`BorrowEventPublisher` 不用构造器注入监听器，避免 `BorrowEventListener` 多候选歧义 |
| `@Monitored` 必须有业务接口 | `LibraryService implements LibraryOperations`，代理后仍按接口类型获取 |

`Book`、`BorrowRecord`、`BorrowSucceededEvent` 是**领域对象**而非容器 Bean：`Book` 由调用方或 `BookStore` 直接创建，
不参与代理与生命周期管理。

### 2.2 装配契约（跨成员集成必须对齐）

容器按**类型**解析构造器参数，因此“同一接口在容器中只能有一个实现 Bean”即契约。成员 5 的
`LibraryRuntime` 采用显式 `register(name, class, SINGLETON)`，以下名称与类型组合必须被支持：

| Bean 名称 | 类 | 构造器依赖（按类型解析） | 提供方 |
| :--- | :--- | :--- | :--- |
| `bookCatalog` | `TestBookCatalog`（实现 `BookCatalog`） | — | 成员 5 夹具 |
| `borrowRecordStore` | `BorrowRecordStore` | — | 成员 4 |
| `borrowEventPublisher` | `BorrowEventPublisher` | — | 成员 4 |
| `borrowPolicyRouter` | `BorrowPolicyRouter` | — | 成员 4 |
| `standardBorrowWorkflow` | `StandardBorrowWorkflow` | `BookCatalog`、`BorrowPolicyRouter`、`BorrowEventPublisher`、`BorrowRecordStore` | 成员 4 |
| `noticeListener` | `NoticeListener` | `NoticeSender` | 成员 4 |
| `auditListener` | `AuditListener` | — | 成员 4 |
| `libraryService` | `LibraryService` | `BookCatalog`、`AbstractBorrowWorkflow`、`BorrowRecordStore` | 成员 4 |
| `noticeSender` | `RecordingLibraryNoticeSender` 或 `SmsNoticeAdapter` | — / `LegacySmsClient` | 成员 5 夹具 / 成员 3 |

集成要点：

1. **监听器在装配期登记**：`BorrowEventPublisher` 无参构造，监听器由装配方在 `start()` 后调用
   `addListener(...)` 登记，顺序为“通知 → 审计”；同一实例重复登记会被忽略，保证每个监听器只收一次。
2. **`NoticeSender` 在容器中必须唯一**：`NoticeListener` 按类型注入，若同时注册邮件实现与短信适配器会抛
   `NoUniqueBeanDefinitionException`；切换渠道的正确做法是注册**一个** `noticeSender`，只替换其实现类。
3. **目录扫描不覆盖 JAR**：`DirectoryComponentScanner` 只识别 `file:` 协议编译输出目录。在 `minispring-tests`
   中 `demo-library` 是以 JAR 形式挂载的，因此必须显式 `register(...)`，不能依赖 `scan(...)`。
4. `LibraryService` 的 `AbstractBorrowWorkflow` 参数由容器解析到唯一的 `StandardBorrowWorkflow` Bean
   （`template/AbstractBorrowWorkflow` 只按类型参与解析，具体 Bean 仍是根包的 `standardBorrowWorkflow`）。

### 2.3 图书目录入口

`LibraryOperations` 不含“新增图书”能力，目录由 `BookCatalog` 承担，供夹具与演示写入初始藏书：

| 方法 | 语义 |
| :--- | :--- |
| `Book(String bookId, String title, BookStatus initialStatus)` | 创建领域对象；`initialStatus` 仅用于挑选**初始状态对象** |
| `void BookCatalog.add(Book book)` | 登记图书；`BookStore` 实现拒绝重复编号（`BOOK_ALREADY_EXISTS:<bookId>`） |
| `Book BookCatalog.find(String bookId)` | 按编号查找，未登记返回 `null`（由业务层转成明确异常） |

---

## 3. 计算模型（案例二）：图书状态转换与借阅判定

### 3.1 状态与核心数据结构

- 图书状态：$S \in \{\text{AVAILABLE}, \text{BORROWED}, \text{MAINTENANCE}\}$
- 单册图书：$\text{Book} = (\text{bookId}, \text{title}, s)$，其中 $s$ 为当前 `BookState` 对象
- 成功借阅记录总数：$R$（`BorrowRecordStore.count()`，**单调不减**，归还**不**减少）
- 事件发布计数：$E$；通知监听器调用计数：$N$；审计监听器调用计数：$A$

### 3.2 状态转换表（含失败不变式）

| # | 当前状态 $s$ | 操作 | 判定函数 | 目标状态 $s'$ | $R$ | $E$ / $N$ / $A$ | 验证用例 |
| :-- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| S1 | `AVAILABLE` | `borrow(STUDENT)` | 允许（14 天） | `BORROWED` | $R+1$ | $+1$ / $+1$ / $+1$ | T15、L01 |
| S2 | `AVAILABLE` | `borrow(TEACHER)` | 允许（30 天） | `BORROWED` | $R+1$ | $+1$ / $+1$ / $+1$ | T15、L02 |
| S3 | `BORROWED` | `borrow(任意)` | **拒绝**，抛 `BorrowRejectedException` | `BORROWED`（不变） | 不变 | 不变 | T15、T16、L03 |
| S4 | `MAINTENANCE` | `borrow(任意)` | **拒绝**，抛 `BorrowRejectedException` | `MAINTENANCE`（不变） | 不变 | 不变 | T15、L04 |
| S5 | `BORROWED` | `return` | 允许 | `AVAILABLE` | 不变 | 不变 | T15、L05 |
| S6 | `AVAILABLE` | `return` | **拒绝**，抛 `BorrowRejectedException` | `AVAILABLE`（不变） | 不变 | 不变 | 成员 4 自测 |
| S7 | `MAINTENANCE` | `return` | **拒绝**，抛 `BorrowRejectedException` | `MAINTENANCE`（不变） | 不变 | 不变 | 成员 4 自测 |
| S8 | 任意 | `borrow(未知 bookId)` | **拒绝**，抛 `BookNotFoundException` | — | 不变 | 不变 | 成员 4 自测 |
| S9 | 任意 | `borrow(null readerType)` | **拒绝**，抛 `BorrowRejectedException` | — | 不变 | 不变 | 成员 4 自测 |

> 说明：`MAINTENANCE` 图书由调用方以 `new Book(bookId, title, BookStatus.MAINTENANCE)` 登记（见 §2.3）。
> B01–B07 未要求“报修/修复”入口，因此**不额外提供**转入/转出 `MAINTENANCE` 的业务方法（避免超出任务书范围）。
> S6–S9 未被成员 5 的验收用例覆盖，由成员 4 的本地夹具验证，结论记录在本节而不冒充测试结果。

### 3.2.1 可观察输出约定

所有拒绝都由状态对象或业务入口在**迁移/记账之前**判定，异常消息采用固定三段式，便于人工排查与测试定位：

| 拒绝场景 | 异常类型 | 消息格式 | 示例 |
| :--- | :--- | :--- | :--- |
| 当前状态不允许该动作 | `BorrowRejectedException` | `INVALID_TRANSITION:<当前状态>:<动作>` | `INVALID_TRANSITION:BORROWED:borrow` |
| 未登记/为空的借阅身份 | `BorrowRejectedException` | `NO_POLICY_FOR_READER_TYPE:<ReaderType>` | `NO_POLICY_FOR_READER_TYPE:null` |
| 参数为空 | `BorrowRejectedException` | `INVALID_ARGUMENT:<参数名>` | `INVALID_ARGUMENT:bookId` |
| 未知图书编号 | `BookNotFoundException` | `BOOK_NOT_FOUND:<bookId>` | `BOOK_NOT_FOUND:B999` |
| 重复登记图书 | `IllegalArgumentException` | `BOOK_ALREADY_EXISTS:<bookId>` | `BOOK_ALREADY_EXISTS:B001` |

成功路径的可观察输出同样固定：

| 输出 | 格式 | 示例 |
| :--- | :--- | :--- |
| 通知文案（`NoticeSender.send` 的 message） | `图书已借出:<bookId>:<borrowDays>` | `图书已借出:B-001:14` |
| 审计流水（`AuditListener.getEntries()`） | `<borrowerId>:<bookId>:<borrowDays>` | `S-2024-001:B-001:14` |
| 提交台账（`StandardBorrowWorkflow.getCommittedEvents()`） | `BorrowSucceededEvent` 列表 | — |

### 3.3 不变式（Invariants）

- **I1 记录单调性**：任意时刻 $R = $ 历史成功借阅次数，且永不递减；归还**不**使 $R$ 减少。
- **I2 记录唯一性**：只有 S1 / S2 两条成功迁移会使 $R$ 增加，且每次恰好 $+1$。
- **I3 失败零副作用**：任一拒绝路径（S3、S4、S6、S7、S8、S9）执行后，四元组
  $(s, R, E, \text{监听器内部状态})$ **完全不变**——状态不改、记录不改、事件不发布、监听器零调用。
- **I4 事件一致性**：每次借阅成功恰好发布 1 次事件，通知监听器与审计监听器各被调用 1 次；
  借阅失败与归还操作**永不**发布事件。
- **I5 天数合法性**：返回值只可能是 14 或 30，由策略对象决定，业务类内不出现 `if (readerType == ...)`。

---

## 4. 业务层四处设计模式落地证据（防伪自查）

| # | 模式 | 关键类与接口 | 一次可观察执行过程 | 严禁混淆的伪实现 |
| :-- | :--- | :--- | :--- | :--- |
| 7 | **策略模式** | `strategy/BorrowPolicy`、`strategy/StudentBorrowPolicy`、`strategy/TeacherBorrowPolicy`、`BorrowPolicyRouter` | `borrowBook(...)` → `router.policyFor(STUDENT)` 从 `EnumMap` 取出 `StudentBorrowPolicy` → `policy.borrowDays()` 得 14 | 在 `LibraryService` 内写 `if (type == STUDENT) return 14 else 30` |
| 8 | **状态模式** | `Book`、`state/BookState`、`state/BaseBookState`、`state/AvailableState`、`state/BorrowedState`、`state/MaintenanceState` | `book.borrow()` 委托当前状态 `state.onBorrow()`；`AvailableState` 返回后继状态 `BorrowedState.instance()`，由上下文写回；`BorrowedState` 未覆写 `onBorrow`，由基类抛 `INVALID_TRANSITION:BORROWED:borrow` | `switch (status) { case AVAILABLE -> ...; }` 把规则写在服务类里 |
| 9 | **模板方法模式** | `template/AbstractBorrowWorkflow`（`public final execute(...)`）+ `StandardBorrowWorkflow`（覆写 `afterBorrowCommitted`） | `execute` 固定顺序执行；`StandardBorrowWorkflow` 在钩子里把事件追加进 `committedEvents`，随后才由模板发布事件 | 主流程只有 `final` 方法且子类无任何真实扩展点；或把流程写成 `private` 无法扩展 |
| 10 | **观察者模式** | `event/BorrowSucceededEvent`、`event/BorrowEventListener`、`BorrowEventPublisher`、`NoticeListener`、`AuditListener` | 装配期 `publisher.addListener(noticeListener)`、`addListener(auditListener)`；借阅成功时 `publisher.publish(event)` 同步遍历 → `NoticeListener` 调 `NoticeSender.send(...)`、`AuditListener` 追加审计条目 | 在 `LibraryService.borrowBook` 里直接 `noticeSender.send(...)` + `auditLog.add(...)` 硬编码调用 |

### 4.1 模板方法的具体步骤序列（`execute` 内部）

| 步骤 | 性质 | 行为 | 失败时的后果 |
| :-- | :--- | :--- | :--- |
| 1. `validate` | 固定 | 校验 `borrowerId` / `bookId` 非空 | 抛 `BorrowRejectedException`，零副作用 |
| 2. `locate` | 固定 | `BookCatalog.find(bookId)` | 抛 `BookNotFoundException`，零副作用 |
| 3. `resolvePolicy` | 固定 | `BorrowPolicyRouter.policyFor(readerType)`，再取 `borrowDays()` | 抛 `BorrowRejectedException`，零副作用 |
| 4. `commitBorrow` | 固定（调用状态对象） | `book.borrow()` 完成状态迁移 → `BorrowRecordStore.append(...)` | 状态拒绝时抛异常，零副作用（不记账、不发布） |
| 5. `afterBorrowCommitted` | **可覆写钩子** | `StandardBorrowWorkflow` 覆写：把事件追加进自身台账 | 与事件发布解耦，不改变主流程结果 |
| 6. `publish` | 固定 | `BorrowEventPublisher.publish(event)` 同步派发 | 监听器异常按运行时异常向上传播，**不吞异常** |

> 关键顺序保证 I4：`publish` 只在第 4 步**成功之后**才被调用，任何拒绝路径天然跳过第 5、6 步。

---

## 5. 业务层设计决策记录（ADR-05）

### ADR-05-01：状态用“对象 + 状态自迁移”，而不是“枚举 + switch”

- **决策议题**：`BookStatus` 已是冻结枚举，如何同时满足“用枚举标识状态”与“必须用真正的状态模式”？
- **最终方案**：`BookStatus` 仅作**对外只读标识**（`status()` / `getBookStatus()` 的返回值）与**初始状态选择键**；
  行为与迁移全部交给 `BookState` 实现类。`Book` 持有 `BookState state`，`borrow()` / `returnBook()` 只做委托，
  由状态对象返回后继状态、上下文私有方法写回（`transitionTo` 为 `private`，拒绝 `null`）。
  初始状态用 `EnumMap<BookStatus, BookState>` 查表，**不存在 `switch`**。
- **放弃的替代方案**：`switch (status)` 集中写在 `LibraryService`。
- **放弃理由**：新增状态必须改服务类主流程，违反开闭原则，且与任务书第 4 节第 8 行“仅用枚举 + switch”伪实现判定冲突。
- **代价**：四个轻量状态类；迁移动作分散在各状态内，需要 `Book` 作为唯一入口保证可追溯。

### ADR-05-02：借阅流程放在模板方法，`LibraryService` 只做门面与增强入口

- **决策议题**：借阅的“校验 → 取书 → 解析天数 → 迁移 → 记账 → 发事件”写在哪里？
- **最终方案**：写入 `AbstractBorrowWorkflow.execute(...)`（`final`，顺序不可被破坏），
  `LibraryService` 只委派并把方法暴露为 `@Monitored` 的业务接口实现。
- **放弃的替代方案**：全部逻辑写在 `LibraryService.borrowBook` 中，用 `protected` 方法模拟扩展点。
- **放弃理由**：`LibraryService` 会同时承担“对外接口实现”和“流程编排”两种变化原因；且没有真实子类时
  无法证明模板方法存在扩展点。抽出骨架后，`StandardBorrowWorkflow` 对 `afterBorrowCommitted` 的覆盖是可观察的真实扩展。

### ADR-05-03：通知渠道切换靠“接口 + 按类型注入”，主流程与监听器零修改

- **决策议题**：邮件实现与短信适配器（成员 3 的 `EmailNoticeSender` / `SmsNoticeAdapter`）如何接入而不污染借阅流程？
- **最终方案**：`NoticeListener` 的构造器只依赖冻结接口 `edu.course.library.notice.NoticeSender`，
  由容器按类型注入。切换渠道时只替换容器中**唯一**的 `noticeSender` Bean 实现类，
  `LibraryService`、`AbstractBorrowWorkflow`、`NoticeListener` **一行都不用改**。
- **放弃的替代方案（一）**：`@Qualifier("emailNotice")` 按名称绑定。放弃理由：名称绑定会让“切换渠道”变成改注解，
  且成员 5 的夹具只注册了一个 `noticeSender`，按名称绑定会直接注入失败。
- **放弃的替代方案（二）**：在 `NoticeListener` 内 `new EmailNoticeSender()` 或按渠道枚举分支。
  放弃理由：业务层会反向依赖成员 3 的具体类，切换渠道必然改业务代码，直接违反 B07。
- **代价**：容器中 `NoticeSender` 必须唯一，同一时刻只能挂一种渠道（B07 只要求可替换，不要求并存）。

### ADR-05-04：业务异常类型的选取

- **决策议题**：冻结契约只写了“抛出明确业务异常”，未规定类型。
- **最终方案**：
  - 状态/参数规则被拒绝 → `BorrowRejectedException extends IllegalStateException`（位于 `edu.course.library`）
  - 未知图书编号 → `BookNotFoundException extends IllegalArgumentException`（位于 `edu.course.library`）
- **理由**：成员 5 的 `LibraryBusinessAcceptanceTest` / `LibraryIntegrationAcceptanceTest` 以
  `assertThrows(BorrowRejectedException.class, ...)` 断言，类名与包名因此被冻结；同时继承 JDK 标准异常，
  使调用方按 `IllegalStateException` / `IllegalArgumentException` 捕获也能成立。
- **放弃的替代方案**：放在 `edu.course.library.exception` 子包并命名为 `BorrowOperationException`。
  放弃理由：与成员 5 已提交的验收 import 不一致，会在合并后直接编译失败。

### ADR-05-05：对第 3 次实践工程（GoF 重构版）的借鉴与裁剪

第 3 次实践工程是**教学基线**（Strategy / Template Method / State 三模式），规则集与本次大作业**不等价**，
因此只借鉴结构与手法，不移植其业务规则。

**采纳**（结构与手法）：

| 借鉴点 | 第 3 次实践中的形态 | 本次落地 |
| :--- | :--- | :--- |
| 状态共享基类 + 默认拒绝 | `BaseBookState` 用 `invalid(action)` 统一抛异常，状态类只覆写合法动作 | `BaseBookState` 统一产生 `INVALID_TRANSITION:<状态>:<动作>`；`MaintenanceState` 不覆写任何动作 |
| 稳定可断言的拒绝消息 | `INVALID_TRANSITION:AVAILABLE:return` | 纳入 §3.2.1 消息约定 |
| 上下文迁移入口带校验 | `BookCopy.transitionTo(next)` 判空后赋值 | `Book.transitionTo(BookState)` 为私有方法，拒绝 `null`；后继状态由状态对象返回 |
| 策略按身份用 `EnumMap` 路由 | `BorrowPolicy` 内部 `EnumMap<UserType, BorrowRule>` | `BorrowPolicyRouter` 内部 `EnumMap<ReaderType, BorrowPolicy>`，未命中抛 `NO_POLICY_FOR_READER_TYPE` |
| 模板方法 `final` 主流程 + 可覆写钩子 | `BorrowProcessor.process` 为 `final`，`afterSuccess` 可覆写 | `AbstractBorrowWorkflow.execute` 为 `final`，`afterBorrowCommitted` 为受保护钩子 |

**拒绝移植**（超出本次任务边界，AGENTS 第 1.4 条红线）：

| 第 3 次实践中的内容 | 拒绝原因 |
| :--- | :--- |
| `RESTRICTED` 受限图书判定 | B01–B07 无此规则，属擅自扩大范围 |
| `maxActiveBooks`（5 / 10 / 15）在借上限 | 同上 |
| `VIP` 身份与 `VipBorrowRule` | `ReaderType` 已冻结为 `STUDENT` / `TEACHER`，不得扩展 |
| `RESERVED` 预约状态与 `reserve` / `cancelReservation` | 任务书明确“不做预约”；`BookStatus` 已冻结为三态 |
| 30 / 90 / 60 天借期 | 与 B01 冲突（必须为 14 / 30 天） |
| 审计写在模板方法 `afterSuccess` 钩子 | 本次要求**观察者模式**：审计必须由 `AuditListener` 订阅事件完成，模板钩子只保留“提交台账”这一最小扩展证据 |
| `BorrowApplicationService` / `PatternDemo` / `Class03Application` 入口类 | 演示入口由成员 3 按 TASKS.md 统一编写并接入 `README` |

> 结论：本次实现的**形态**与第 3 次实践同源（状态对象化、策略按身份路由、模板方法固定骨架），
> 但**规则集**严格以 B01–B07 为准；审计从模板钩子迁移到观察者链路，以满足 11 处模式矩阵第 10 项。

---

## 6. 与验收测试的对应关系

| 规则 / 不变式 | 行为点 | 覆盖它的验收用例 |
| :--- | :--- | :--- |
| B01、I5 | 学生 14 天、教师 30 天，返回值精确匹配 | T15 `t15_studentBorrowsForFourteenDays` / `t15_teacherBorrowsForThirtyDays`；L01 / L02 |
| B02–B05、I1–I3 | 三态迁移、拒绝路径状态与记录零变化、归还恢复可借 | T15 `t15_rejectsBorrowedAndMaintenanceBookWithoutSideEffects` / `t15_returnedBookBecomesAvailableAgain`；L03 / L04 / L05 |
| B06、I4 | 成功恰好 1 次事件、两监听器各 1 次；失败零事件 | T16 `t16_successPublishesEventToBothListenersOnce` / `t16_failurePublishesNoEvent` |
| B07 | `@Monitored` 生效、拦截器轨迹固定、短信渠道零改主流程 | L06 `l06_monitoredMethodInvocationThroughContainer`；L07 / T18 |
| B07 短信适配 | `SmsNoticeAdapter` 组合 `LegacySmsClient`，`pushText` 返回 false 抛 `NoticeSendException` | T17、L08（成员 3 实现，本文只约束接口） |

> 本文档不声明任何测试结果数字；`mvn clean verify` 的真实 Surefire 统计由成员 5 在
> `docs/06-patterns-and-tests.md` 中统一汇总。

---

## 7. 已知限制

1. 借阅记录只保存累计条数与明细（借阅人、身份、书号、天数），不提供按借阅人/图书的历史查询。
2. 图书目录为进程内固定数据，不提供删除图书接口；`BookStore` 拒绝重复编号登记。
3. `MAINTENANCE` 状态只用于演示拒绝语义，没有报修流转入口。
4. 完全单线程语义，不做并发控制。
5. 事件发布为**同步**调用：监听器抛异常会直接传播给借阅调用方（不吞异常、不做补偿）。
6. 容器中 `NoticeSender` 同时只能存在一个实现，因此邮件与短信渠道不能并存（B07 只要求可替换）。
