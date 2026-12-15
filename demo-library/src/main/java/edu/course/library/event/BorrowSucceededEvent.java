package edu.course.library.event;

import edu.course.library.ReaderType;

/**
 * 借阅成功事件（不可变记录），由观察者模式中的事件发布器同步派发。
 *
 * @param borrowerId 借阅人编号
 * @param readerType 借阅人身份
 * @param bookId     图书编号
 * @param borrowDays 本次借期天数（14 或 30，由借阅策略决定）
 */
public record BorrowSucceededEvent(String borrowerId, ReaderType readerType, String bookId, int borrowDays) {

    /**
     * 通知文案：包含图书编号与借期，供通知监听器直接使用。
     */
    public String noticeText() {
        return "图书已借出:" + bookId + ":" + borrowDays;
    }
}
