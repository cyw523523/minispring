package edu.course.minispring.core;

import java.util.Collection;
import java.util.List;

/**
 * Bean 定义注册表接口。显式 register() 与选做 @Component 扫描均统一写入同一注册表。
 */
public interface BeanDefinitionRegistry {

    void registerBeanDefinition(BeanDefinition beanDefinition);

    boolean containsBeanDefinition(String name);

    BeanDefinition getBeanDefinition(String name);

    List<String> getBeanNamesForType(Class<?> requiredType);

    Collection<BeanDefinition> getAllBeanDefinitions();
}
