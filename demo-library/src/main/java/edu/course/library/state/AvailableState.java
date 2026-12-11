package edu.course.library.state;

import edu.course.library.BookStatus;

/**
 * 可借状态：唯一允许“借出”的起始状态（B03）。
 */
public final class AvailableState extends BaseBookState {

    private static final AvailableState INSTANCE = new AvailableState();

    private AvailableState() {
    }

    public static AvailableState instance() {
        return INSTANCE;
    }

    @Override
    public BookStatus status() {
        return BookStatus.AVAILABLE;
    }

    @Override
    public BookState onBorrow() {
        return BorrowedState.instance();
    }
}
