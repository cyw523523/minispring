package edu.course.minispring.tests.support;

import edu.course.library.notice.NoticeSender;

import java.util.ArrayList;
import java.util.List;

/**
 * 图书借阅通知的可观察测试替身（实现 demo-library 的 notice.NoticeSender 接口）。
 *
 * <p>由测试以名称 "noticeSender" 注册，替换真实邮件实现，
 * 使 NoticeListener 的主体逻辑保持不变，同时可断言收件人、正文与发送次数。
 */
public class RecordingLibraryNoticeSender implements NoticeSender {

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
