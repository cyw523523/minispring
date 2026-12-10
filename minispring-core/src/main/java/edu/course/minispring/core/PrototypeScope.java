package edu.course.minispring.core;

import java.util.Objects;

/**
 * 原型作用域策略（框架策略模式实现二）。
 * 每次请求都通过 ObjectFactory 创建全新实例并执行依赖注入与 @Init，容器不缓存也不负责自动销毁。
 */
public class PrototypeScope implements Scope {

    @Override
    public ScopeType getScopeType() {
        return ScopeType.PROTOTYPE;
    }

    @Override
    public Object get(String beanName, ObjectFactory<?> objectFactory) {
        Objects.requireNonNull(beanName, "beanName must not be null");
        Objects.requireNonNull(objectFactory, "objectFactory must not be null");
        return objectFactory.getObject();
    }
}
