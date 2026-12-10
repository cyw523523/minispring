package edu.course.minispring.core;

import edu.course.minispring.core.exception.BeanDefinitionException;
import edu.course.minispring.core.exception.NoSuchBeanDefinitionException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 默认 Bean 定义注册表实现：保证名称唯一（禁止覆盖）、按注册顺序保留元信息、按类型可赋值关系检索。
 */
public class DefaultBeanDefinitionRegistry implements BeanDefinitionRegistry {

    private final Map<String, BeanDefinition> definitions = new LinkedHashMap<>();

    @Override
    public void registerBeanDefinition(BeanDefinition beanDefinition) {
        Objects.requireNonNull(beanDefinition, "beanDefinition must not be null");
        String name = beanDefinition.name();
        if (definitions.containsKey(name)) {
            throw new BeanDefinitionException("Duplicate bean name registration is not allowed: [" + name + "]");
        }
        definitions.put(name, beanDefinition);
    }

    @Override
    public boolean containsBeanDefinition(String name) {
        return name != null && definitions.containsKey(name);
    }

    @Override
    public BeanDefinition getBeanDefinition(String name) {
        BeanDefinition definition = definitions.get(name);
        if (definition == null) {
            throw new NoSuchBeanDefinitionException("No bean named [" + name + "] is registered");
        }
        return definition;
    }

    @Override
    public List<String> getBeanNamesForType(Class<?> requiredType) {
        Objects.requireNonNull(requiredType, "requiredType must not be null");
        List<String> matches = new ArrayList<>();
        for (BeanDefinition definition : definitions.values()) {
            if (requiredType.isAssignableFrom(definition.beanClass())) {
                matches.add(definition.name());
            }
        }
        return Collections.unmodifiableList(matches);
    }

    @Override
    public Collection<BeanDefinition> getAllBeanDefinitions() {
        return Collections.unmodifiableCollection(definitions.values());
    }
}
