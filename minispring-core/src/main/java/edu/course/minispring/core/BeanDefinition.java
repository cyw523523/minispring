package edu.course.minispring.core;

import edu.course.minispring.core.exception.BeanDefinitionException;

/**
 * Bean 元信息定义：只保存名称、实现类与作用域，不负责实例化对象。
 */
public record BeanDefinition(String name, Class<?> beanClass, ScopeType scopeType) {

    public BeanDefinition {
        if (name == null || name.isBlank()) {
            throw new BeanDefinitionException("Bean name must not be null or blank");
        }
        if (beanClass == null) {
            throw new BeanDefinitionException("Bean class must not be null for bean [" + name + "]");
        }
        if (scopeType == null) {
            throw new BeanDefinitionException("ScopeType must not be null for bean [" + name + "]");
        }
    }
}
