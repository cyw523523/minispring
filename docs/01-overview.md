# 项目概览、目标边界与全局问题模型

## 1. 项目目标与定位

本项目以课程《软件开发框架与设计模式实践》综合大作业任务书为依据，在不引入 Spring Framework、Guice、CGLIB 等任何现成 IoC/AOP 容器或字节码增强框架的前提下，基于 **JDK 21 + Maven 多模块 + JUnit 5** 从零自研轻量级容器框架 `minispring-core`，并将**校园场地登记（`demo-venue`）**与**简化图书借阅（`demo-library`）**两套内存业务系统接入该框架，通过真实可复现的自动化测试套件 `minispring-tests` 全面验证框架核心机制、业务规则、十一处设计模式落地以及 100% 框架业务解耦。

## 2. 实际完成情况

| 交付维度 | 要求范围 | 实际完成状态 |
| :--- | :--- | :--- |
| 多模块工程结构 | `minispring-core`、`demo-venue`、`demo-library`、`minispring-tests`、父 `pom.xml`、`README.md` | **全部完成**，依赖边界经 `BaselineArchitectureAndContractTest` 与 `AopArchitectureGuardTest` 自动化守卫 |
| IoC 容器核心 | 显式 `register`、按名称/类型查找、状态机 `NEW→RUNNING→CLOSED`、按需创建、幂等 `close`、单构造器 DI、`singleton/prototype`、循环依赖检测与复位、`@Init`/`@Destroy` 逆序清理 | **全部完成**，覆盖 T01–T08 与 E01–E04 |
| AOP 与访问统计 | JDK 接口动态代理、`@Monitored`、日志（外层）+ 耗时（内层）拦截器链、异常原样传播与 `finally` 退出、`MetricsBeanFactory` 装饰器 | **全部完成**，覆盖 T09–T13 与 E05 |
| 自定义注解 | 4 个必做注解 `@Qualifier`、`@Init`、`@Destroy`、`@Monitored` | **全部完成**，均具备 `RUNTIME` 保留策略与精确 `@Target` |
| 进阶选做 | 限定范围的 `@Component` 目录自动扫描（复用同一 `BeanDefinitionRegistry`） | **已完成**（`DirectoryComponentScanner` + `ctx.scan(...)`），`LibraryDemo` 实演示扫描与显式注册协同工作 |
| 两套业务与适配 | 场地登记（V01–V02）、图书借阅 B01–B07（L01–L06）、不可修改第三方 `LegacySmsClient` + `SmsNoticeAdapter`（L07–L08） | **全部完成**，覆盖 T14–T18，`VenueDemo` 与 `LibraryDemo` 均可一键运行 |
| 十一处设计模式 | 框架 6 处 + 业务 5 处，覆盖十类常用设计思想 | **全部完成**，每处均具备真实代码落点与反伪模式断言 |
| 自动化验证 | T01–T18 + 至少 2 项补充异常测试，干净环境执行 `mvn clean verify` | **全部完成**，补充异常测试 E01–E05 全部覆盖，共 **80 个 JUnit 5 用例 100% 通过** |

## 3. 范围边界与已知限制

1. **依赖注入边界**：仅支持具体类且恰好声明一个 `public` 构造器的构造器参数注入；不支持字段注入、Setter 注入、集合注入、值类型（原始类型/`String`）或可选依赖注入。
2. **作用域与线程模型**：仅支持 `SINGLETON` 与 `PROTOTYPE` 两种作用域，面向单线程正确性，不引入多线程并发容器锁；`PROTOTYPE` 不由容器自动执行 `@Destroy`。
3. **代理与拦截边界**：仅支持基于接口的 JDK 动态代理（不引入 CGLIB 或类代理），拦截器固定为“日志外层 → 计时内层”顺序；不支持切点表达式、`Object` 方法增强、事务管理以及原始目标内部 `this.otherMethod()` 自调用增强。
4. **自动扫描边界**：`DirectoryComponentScanner` 仅扫描普通编译输出目录（`file:` 协议）中的 `.class` 文件并直接识别类上的 `@Component`，不扫描 JAR 包或模块路径，也不支持组合/继承元注解；跨模块引用 JAR 时统一使用显式 `register(...)`。
5. **业务系统边界**：所有业务数据均驻留内存，程序退出即丢失；不包含前端页面、数据库、用户登录、HTTP API、真实邮件/短信网关、预约/罚款/库存调拨/到期日计算或事务回滚。

## 4. 全局问题模型与结构边界

### 4.1 为什么需要 MiniSpring（框架职责 vs 业务职责）
- **框架解决的共性重复劳动**：对象的延迟实例化（反射工厂）、多级构造器依赖装配与歧义/循环依赖检测、实例作用域复用（`Scope`）、初始化与逆序资源释放（`@Init`/`@Destroy`）、非侵入式横切日志与耗时监控（JDK 代理 + 拦截器链）、以及容器访问计量（装饰器）。
- **业务模块专注的领域规则**：`demo-venue` 专注场地登记记录、固定回执格式与负责人通知；`demo-library` 专注身份借期策略、三态流转不变式、借阅模板主流程、成功事件广播以及第三方短信接口适配。

### 4.2 模块依赖方向与架构隔离说明
- **复用与稳定结构**：`minispring-core` 通过 `BeanDefinitionRegistry`、`BeanFactory`、`Scope`、`BeanCreator`、`ProxyFactory`、`MethodInterceptor` 等接口沉淀稳定骨架，屏蔽具体业务类型。
- **隔离变化结构**：业务差异隔离在 `demo-venue` 与 `demo-library` 内部；通知渠道变化被隔离在 `NoticeSender` 接口与 `SmsNoticeAdapter` 适配层；统计需求被隔离在 `MetricsBeanFactory` 装饰器中。
- **不可逆依赖边界**：`demo-venue` 与 `demo-library` 仅单向依赖 `minispring-core` 且彼此完全独立；`minispring-core` 绝不反向依赖任何业务包（由 `BaselineArchitectureAndContractTest` 与 `AopArchitectureGuardTest` 在每次构建中静态扫描校验）。因此：
  - 新增第三方短信渠道时，只需在 `demo-library` 新增 `SmsNoticeAdapter` 并更换容器装配绑定，**`minispring-core`、`AbstractBorrowWorkflow`、`NoticeListener` 零修改**；
  - 新增 Bean 访问统计时，只需新增 `MetricsBeanFactory` 包装 `BeanFactory` 并在 `MiniApplicationContext` 外层组合，**`DefaultBeanFactory` 核心创建逻辑与所有业务模块零修改**。
