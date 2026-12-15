package edu.course.library.state;

import edu.course.library.BookStatus;
import edu.course.library.BorrowRejectedException;

/**
 * 图书状态模式的状态接口（B02：真正的状态模式，不得用枚举 + switch 代替）。
 *
 * <p>每个实现类封装“在该状态下某动作是否允许、允许时后继状态是哪个”；
 * 上下文 {@code Book} 只负责委托与保存状态，不含任何状态分支判断。
 */
public interface BookState {

    /**
     * 当前状态对应的对外只读标识。
     */
    BookStatus status();

    /**
     * 执行“借出”，返回后继状态。
     *
     * @throws BorrowRejectedException 当前状态不允许借出
     */
    BookState onBorrow();

    /**
     * 执行“归还”，返回后继状态。
     *
     * @throws BorrowRejectedException 当前状态不允许归还
     */
    BookState onReturn();
}
