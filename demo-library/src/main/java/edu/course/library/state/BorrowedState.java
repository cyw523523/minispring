package edu.course.library.state;

import edu.course.library.BookStatus;

/**
 * 已借出状态：拒绝再次借出（B04），允许归还并恢复可借（B05）。
 */
public final class BorrowedState extends BaseBookState {

    @Override
    public BookStatus status() {
        return BookStatus.BORROWED;
    }

    @Override
    public BookState onReturn() {
        return new AvailableState();
    }
}
