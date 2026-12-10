# MiniSpring 综合大作业工程

基于 JDK 21 与 Maven 多模块构建的自研轻量级 IoC/AOP 框架（`minispring-core`）及两套内存业务验证应用（场地登记 `demo-venue`、简化图书借阅 `demo-library`）。

## 1. 环境要求

- **JDK**: JDK 21（`pom.xml` 已锁定 `<maven.compiler.release>21</maven.compiler.release>`）
- **Maven**: Maven 3.9+
- **测试框架**: JUnit 5 (`5.11.4`)
- **禁止依赖**: 本工程不引入 Spring Framework、Guice、CGLIB 等现成 IoC/AOP 容器。

## 2. 模块结构

```text
minispring-project/
├── pom.xml                  # Maven 多模块父工程
├── AGENTS.md                # 全组 AI Coding Agent 共享开发规范与红线
├── TASKS.md                 # 5 人小组分工与协作流程
├── README.md                # 构建、测试与业务演示说明
├── docs/                    # 设计文档 Markdown 素材与架构图源码
├── minispring-core/         # 自研 IoC/AOP 容器核心（零业务依赖）
├── demo-venue/              # 业务应用一：校园场地登记系统
├── demo-library/            # 业务应用二：简化图书借阅系统（含第三方短信适配）
└── minispring-tests/        # 独立框架单测、业务单测与端到端集成测试（T01–T18）
```

## 3. 构建与测试命令

在项目根目录执行：

```bash
mvn clean verify
```

> 说明：执行后会依次编译全部模块并运行 `minispring-tests` 中的全部自动化测试。

## 4. 业务演示方法

> （待成员 3、成员 4 完成演示入口后补充精确的 `mvn exec:java` 或 `java -cp` 运行命令）

- 场地登记演示（V01–V02）：待补充
- 图书借阅与短信适配演示（L01–L08）：待补充

## 5. 已知限制与边界声明

- 仅支持恰好一个 `public` 构造器的构造器参数注入，不支持字段注入、Setter 注入与集合注入。
- 仅支持 `SINGLETON` 与 `PROTOTYPE` 作用域，且面向单线程场景。
- 仅支持基于接口的 JDK 动态代理与固定顺序的日志/耗时拦截器，不支持 CGLIB、类代理与原始目标内部自调用拦截。
- 业务数据全部保存在内存中，程序退出即丢失，不包含前端、数据库、网络通信或真实短信/邮件网关。
