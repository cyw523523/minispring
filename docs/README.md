# Docs-as-Code 协作目录

各成员不要直接传来传去 `.docx` 文件，统一在本目录通过 Git 提交 Markdown 素材和架构图源码，最后由 **成员 5** 汇总渲染为符合武大计算机学院统一封面的 `MiniSpring项目设计文档.docx`。

## 目录分工约定

- `01-overview.md`（成员 5）：项目目标、边界、完成情况、已知限制、问题模型
- `02-ioc-core.md`（成员 1）：IoC 核心设计、计算模型例①、框架层设计决策记录
- `03-aop-metrics.md`（成员 2）：AOP/拦截器链/访问统计装饰器、执行模型、模式辨析
- `04-demo-venue-and-adapter.md`（成员 3）：场地登记需求实现、短信适配设计证据
- `05-demo-library.md`（成员 4）：图书借阅需求实现、B01–B07、计算模型例②、业务层设计决策记录
- `06-patterns-and-tests.md`（成员 5）：11 处设计模式汇总矩阵、T01–T18 真实测试结果、AI 辅助开发说明
- `07-team-summary.md`（全员各写一段）：成员分工、贡献比例、个人设计实现总结与体会
- `diagrams/`：存放四张核心图源码（`.mmd` / `.puml`）与导出的高清 PNG：
  1. `01-module-dependency`（成员 3）
  2. `02-core-architecture`（成员 1）
  3. `03-bean-creation-sequence`（成员 1）
  4. `04-aop-invocation-sequence`（成员 2）
