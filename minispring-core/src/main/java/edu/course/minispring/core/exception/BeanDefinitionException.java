package edu.course.minispring.core.exception;

/**
 * Bean 定义非法或重复注册时抛出。
 */
public class BeanDefinitionException extends MiniSpringException {
    public BeanDefinitionException(String message) {
        super(message);
    }

    public BeanDefinitionException(String message, Throwable cause) {
        super(message, cause);
    }
}
