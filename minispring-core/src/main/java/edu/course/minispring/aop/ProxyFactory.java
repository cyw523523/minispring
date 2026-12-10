package edu.course.minispring.aop;

/**
 * 动态代理工厂接口（框架代理模式）。
 * 成员 2 实现 JdkProxyFactory，并在 DefaultBeanFactory 中替换默认的 NoOpProxyFactory。
 */
public interface ProxyFactory {

    /**
     * 判断该 Bean 实现类是否包含 @Monitored 方法，需要生成 JDK 接口代理。
     */
    boolean requiresProxy(Class<?> beanClass);

    /**
     * 为原始目标对象生成 JDK 动态代理对象；若类标注了 @Monitored 却未实现任何接口，必须抛出 AopProxyException。
     */
    Object createProxy(Object target, Class<?> beanClass);
}
