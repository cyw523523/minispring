package edu.course.library.state;

import edu.course.library.BookStatus;
import edu.course.library.BorrowRejectedException;

/**
 * 图书状态模式的状态接口（B02：真正的状态模式，不得用枚举 + switch 代替）。
 *
 * 每个实现类封装“在该状态下某动作是否允许、允许时后继状态是哪个”；
 */
public interface BookState {

    BookStatus status();
    BookState onBorrow() throws BorrowRejectedException;
    BookState onReturn();
}

//允许的动作和后继状态