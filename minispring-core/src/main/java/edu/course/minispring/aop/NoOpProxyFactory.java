package edu.course.minispring.aop;

/**
 * 基底占位实现：在成员 2 接入 JdkProxyFactory 前保持核心模块编译通过且默认不拦截。
 */
public class NoOpProxyFactory implements ProxyFactory {

    @Override
    public boolean requiresProxy(Class<?> beanClass) {
        return false;
    }

    @Override
    public Object createProxy(Object target, Class<?> beanClass) {
        return target;
    }
}
