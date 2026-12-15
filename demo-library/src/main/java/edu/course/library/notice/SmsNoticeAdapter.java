package edu.course.library.notice;

public final class SmsNoticeAdapter implements NoticeSender {
    private final LegacySmsClient client;

    public SmsNoticeAdapter(LegacySmsClient client) {
        this.client = client;
    }

    @Override
    public void send(String recipient, String message) {
        if (!client.pushText(recipient, message)) {
            throw new NoticeSendException("短信发送失败，LegacySmsClient.pushText 返回 false");
        }
    }
}
