package edu.course.library.state;

import edu.course.library.BookStatus;

/**
 * 已借出状态：拒绝再次借出（B04），允许归还并恢复可借（B05）。
 */
public final class BorrowedState extends BaseBookState {

    private static final BorrowedState INSTANCE = new BorrowedState();

    private BorrowedState() {
    }

    public static BorrowedState instance() {
        return INSTANCE;
    }

    @Override
    public BookStatus status() {
        return BookStatus.BORROWED;
    }

    @Override
    public BookState onReturn() {
        return AvailableState.instance();
    }
}
