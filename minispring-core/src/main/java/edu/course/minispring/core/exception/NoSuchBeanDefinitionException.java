package edu.course.minispring.core.exception;

/**
 * 按名称或按类型查找 Bean 时零候选时抛出。
 */
public class NoSuchBeanDefinitionException extends MiniSpringException {
    public NoSuchBeanDefinitionException(String message) {
        super(message);
    }
}
