package edu.course.library;

/**
 * 借阅规则被拒绝时抛出的业务异常（B04、B05：非法状态借阅/归还，以及非法入参）。
 *
 * <p>继承 {@link IllegalStateException}：调用方既可精确捕获本类型，也可按标准 JDK 异常层次捕获。
 */
public class BorrowRejectedException extends IllegalStateException {

    public BorrowRejectedException(String message) {
        super(message);
    }
}
