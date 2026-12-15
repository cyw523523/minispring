package edu.course.library.strategy;

/**
 * 教师借阅策略：30 天（B01）。
 */
public final class TeacherBorrowPolicy implements BorrowPolicy {

    public static final int BORROW_DAYS = 30;

    @Override
    public int borrowDays() {
        return BORROW_DAYS;
    }
}
