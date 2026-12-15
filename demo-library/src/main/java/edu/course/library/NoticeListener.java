package edu.course.library;

import edu.course.library.event.BorrowEventListener;
import edu.course.library.event.BorrowSucceededEvent;
import edu.course.library.notice.NoticeSender;
import edu.course.minispring.annotation.Component;

/**
 * 通知监听器（观察者模式观察者一）：把借阅成功事件转成对 {@link NoticeSender} 的一次调用。
 *
 * <p>B07 可替换性证据：本类只依赖冻结接口 {@link NoticeSender}，具体渠道（邮件实现或短信适配器）
 * 由装配方按类型注入；切换渠道时本类与借阅主流程均零修改。
 */
@Component
public final class NoticeListener implements BorrowEventListener {

    private final NoticeSender noticeSender;

    public NoticeListener(NoticeSender noticeSender) {
        this.noticeSender = noticeSender;
    }

    @Override
    public void onBorrowSucceeded(BorrowSucceededEvent event) {
        noticeSender.send(event.borrowerId(), event.noticeText());
    }
}
