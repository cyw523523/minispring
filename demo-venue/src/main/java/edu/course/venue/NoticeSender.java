package edu.course.venue;

/**
 * 场地登记系统通知发送接口。
 * 成员 3 实现 CampusNoticeSender 与 EmailNoticeSender，并在 VenueService 构造器通过 @Qualifier("emailNotice") 精确注入。
 */
public interface NoticeSender {

    void send(String recipient, String message);
}
