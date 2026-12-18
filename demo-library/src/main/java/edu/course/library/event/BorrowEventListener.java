package edu.course.library.event;
/**
 * 借阅成功事件监听器（B06：通知与审计各收到一次）。
 */
public interface BorrowEventListener {
    void onBorrowSucceeded(BorrowSucceededEvent event);
}
