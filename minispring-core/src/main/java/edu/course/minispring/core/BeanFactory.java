package edu.course.minispring.core;

/**
 * 统一 Bean 获取接口。DefaultBeanFactory 负责核心获取逻辑，MetricsBeanFactory 以装饰器模式包装此接口。
 */
public interface BeanFactory {

    Object getBean(String name);

    <T> T getBean(Class<T> requiredType);
}
