package edu.course.library.notice;

/**
 * 图书借阅系统通知接口（已冻结，供成员 4 的 NoticeListener 依赖，由成员 3 提供邮件实现与 SmsNoticeAdapter 适配实现）。
 */
public interface NoticeSender {

    void send(String recipient, String message);
}
