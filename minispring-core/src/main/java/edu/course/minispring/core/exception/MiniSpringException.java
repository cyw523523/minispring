package edu.course.minispring.core.exception;

/**
 * MiniSpring 框架统一运行时异常基类。
 */
public class MiniSpringException extends RuntimeException {
    public MiniSpringException(String message) {
        super(message);
    }

    public MiniSpringException(String message, Throwable cause) {
        super(message, cause);
    }
}
