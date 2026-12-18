package edu.course.library.state;

import edu.course.library.BorrowRejectedException;

/**
 * 状态实现共享基类：默认把所有动作视为非法迁移。
 */
public abstract class BaseBookState implements BookState {

    @Override
    public BookState onBorrow() {
        throw invalid("borrow");
    }

    @Override
    public BookState onReturn() {
        throw invalid("return");
    }

    protected BorrowRejectedException invalid(String action) {
        return new BorrowRejectedException("INVALID_TRANSITION:" + status() + ":" + action);
    }
}
