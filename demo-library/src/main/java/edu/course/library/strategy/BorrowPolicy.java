package edu.course.library.strategy;

/**
 * 借阅期限策略（B01：策略模式）。
 *
 * <p>每个实现类封装一种读者身份的借期规则；业务类只依赖本接口，
 * 绝不出现 {@code if (readerType == ...)} 之类的分支。
 */
public interface BorrowPolicy {

    /**
     * 本次借阅允许的天数。
     */
    int borrowDays();
}
