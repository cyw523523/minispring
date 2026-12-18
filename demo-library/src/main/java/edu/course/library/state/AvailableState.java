package edu.course.library.state;

import edu.course.library.BookStatus;

/**
 * 可借状态：唯一允许“借出”的起始状态（B03）。
 *
 * <p>状态对象无内部状态，由上下文直接创建；是否允许以及后继状态完全由当前状态类型决定。
 */
public final class AvailableState extends BaseBookState {

    @Override
    public BookStatus status() {
        return BookStatus.AVAILABLE;
    }

    @Override
    public BookState onBorrow() {
        return new BorrowedState();
    }
}
