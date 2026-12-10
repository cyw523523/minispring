package edu.course.minispring.core.exception;

/**
 * Bean 实例化、构造器校验、依赖类型不兼容、初始化或代理类型不匹配时抛出。
 */
public class BeanCreationException extends MiniSpringException {
    public BeanCreationException(String message) {
        super(message);
    }

    public BeanCreationException(String message, Throwable cause) {
        super(message, cause);
    }
}
