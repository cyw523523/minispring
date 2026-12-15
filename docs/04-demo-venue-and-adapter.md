# 场地登记与短信适配

## 图 1　模块依赖方向

![模块依赖图](diagrams/01-module-dependency.png)

[Mermaid 源码](diagrams/01-module-dependency.mmd)。箭头从使用方指向依赖方。两个业务模块各自定义 NoticeSender，签名相同，类型独立。这样部署场地应用时只需场地模块和核心模块。核心模块不引用任何业务类型，只有测试模块同时依赖三个模块。

## 场地登记的可观察结果

VenueDemo 将 campusNotice 和 emailNotice 同时注册为单例。VenueService 的第二个构造参数使用 `@Qualifier("emailNotice")`，即使存在两个候选也能选中邮件。调用方按 VenueOperations 接口取代理，只有 reserve 标注了 `@Monitored`，查询数量不会增加监控轨迹。

以小林登记教学楼 201 为例，初始记录数为 n。

| 顺序 | 操作 | 可核对的结果 |
| --- | --- | --- |
| 1 | VenueStore.save 追加记录 | 最后一项为 `A-801:教学楼 201`，数量为 n + 1 |
| 2 | 拼接回执 | `场地已登记:A-801:教学楼 201` |
| 3 | 调用 send | 小林收到一次邮件，校内通知不增加 |
| 4 | 返回回执 | 返回值与邮件正文完全相同 |

记录器通过 List.copyOf 提供只读快照。登记先于通知，通知抛异常时异常向外传播，已保存的登记保留。系统不提供事务回滚。

## 短信适配与渠道切换

图书通知接口的 send 没有返回值，第三方 LegacySmsClient 的 pushText 用布尔值表示结果。SmsNoticeAdapter 通过构造器接收客户端，将 recipient 和 message 原样传给 phone 和 text。每次只调用一次，成功时正常返回，失败时抛出 NoticeSendException。适配器不重试，避免重复发送。

LibraryDemo 扫描图书组件后只注册一种 NoticeSender。选择 email 时注入 EmailNoticeSender，选择 sms 时注册 LegacySmsClient 并注入 SmsNoticeAdapter。两条路径共用同一个借阅入口与 NoticeListener。学生 S-001 借阅 B-001 后，两种渠道记录的正文均为 `图书已借出:B-001:14`，审计次数均为 1。

## 验收依据

| 测试类 | 关注点 |
| --- | --- |
| VenueIntegrationAcceptanceTest | T14、V01、V02 检查回执、通知次数、单例代理与拦截顺序 |
| LibraryBusinessAcceptanceTest | T17 与失败用例检查第三方调用参数、次数和异常转换 |
| LibraryIntegrationAcceptanceTest | L07、T18 检查真实借阅链路中的短信及 AOP |

演示命令见 [README](../README.md)。
