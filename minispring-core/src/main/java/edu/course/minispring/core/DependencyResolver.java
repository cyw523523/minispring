package edu.course.minispring.core;

/**
 * 内部构造器依赖解析回调接口：供 BeanCreator 在创建对象时向 DefaultBeanFactory 递归请求依赖。
 * 重要：内部递归依赖解析不经过 MetricsBeanFactory，因此不会计入外部 getBean 访问统计。
 */
@FunctionalInterface
public interface DependencyResolver {

    Object resolveDependency(Class<?> requiredType, String qualifierName, String requestingBeanName);
}
