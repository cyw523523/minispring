package edu.course.minispring.core;

/**
 * 延迟对象创建回调，供 Scope 策略决定是复用缓存还是按需创建新实例。
 */
@FunctionalInterface
public interface ObjectFactory<T> {
    T getObject();
}
