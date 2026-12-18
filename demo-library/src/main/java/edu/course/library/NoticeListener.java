package edu.course.library;

import edu.course.library.event.BorrowEventListener;
import edu.course.library.event.BorrowSucceededEvent;
import edu.course.library.notice.NoticeSender;
import edu.course.minispring.annotation.Component;

/**
 * 通知监听器（观察者模式观察者一）：把借阅成功事件转成对 {@link NoticeSender} 的一次调用。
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
