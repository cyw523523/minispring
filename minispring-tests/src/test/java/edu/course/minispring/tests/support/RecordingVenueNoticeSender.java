package edu.course.minispring.tests.support;

import edu.course.venue.NoticeSender;

import java.util.ArrayList;
import java.util.List;

/**
 * 场地登记通知的可观察测试替身（实现 demo-venue 的 NoticeSender 接口）。
 *
 * <p>测试以名称 "emailNotice" 注册本类，用来同时验证：
 * 1. VenueService 构造器参数上的 @Qualifier("emailNotice") 确实按名称精确选择依赖；
 * 2. 通知接收者、正文与调用次数可被断言，而不是依赖控制台输出。
 */
public class RecordingVenueNoticeSender implements NoticeSender {

    private final List<String> recipients = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();

    @Override
    public void send(String recipient, String message) {
        recipients.add(recipient);
        messages.add(message);
    }

    public List<String> getRecipients() {
        return List.copyOf(recipients);
    }

    public List<String> getMessages() {
        return List.copyOf(messages);
    }

    public int getCallCount() {
        return recipients.size();
    }
}
