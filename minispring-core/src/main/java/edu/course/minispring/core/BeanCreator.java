package edu.course.minispring.core;

/**
 * 通用反射对象创建接口（框架工厂思想）：不得写死任何业务类。
 * 成员 1 实现单 public 构造器校验、构造器参数解析、依赖递归与实例化。
 */
public interface BeanCreator {

    Object createInstance(BeanDefinition definition);
}
