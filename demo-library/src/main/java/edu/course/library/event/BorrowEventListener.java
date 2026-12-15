package edu.course.library.event;

/**
 * 借阅成功事件监听器（B06：通知与审计各收到一次）。
 */
public interface BorrowEventListener {

    /**
     * 处理一次借阅成功事件；同一事件对每个监听器只投递一次。
     */
    void onBorrowSucceeded(BorrowSucceededEvent event);
}
