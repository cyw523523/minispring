package edu.course.minispring.core;

/**
 * 作用域策略接口（框架策略模式）。
 * 成员 1 在 core 包实现 SingletonScope 与 PrototypeScope。
 */
public interface Scope {

    ScopeType getScopeType();

    Object get(String beanName, ObjectFactory<?> objectFactory);

    default void clear() {
    }
}
