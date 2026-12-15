package edu.course.library.strategy;

/**
 * 学生借阅策略：14 天（B01）。
 */
public final class StudentBorrowPolicy implements BorrowPolicy {

    public static final int BORROW_DAYS = 14;

    @Override
    public int borrowDays() {
        return BORROW_DAYS;
    }
}
