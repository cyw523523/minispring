package edu.course.library.state;

import edu.course.library.BorrowRejectedException;

/**
 * 状态实现共享基类：默认把所有动作视为非法迁移。
 *
 * <p>具体状态只需覆写本状态**允许**的动作，未覆写的动作自动得到
 * {@code INVALID_TRANSITION:<当前状态>:<动作>} 的明确拒绝，杜绝遗漏分支。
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
