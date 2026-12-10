package edu.course.library;

/**
 * 图书状态标识（B02：AVAILABLE / BORROWED / MAINTENANCE）。
 * 注意：具体状态行为必须通过 BookState 状态模式对象实现，不得仅靠枚举加 switch 替代状态模式。
 */
public enum BookStatus {
    AVAILABLE,
    BORROWED,
    MAINTENANCE
}
