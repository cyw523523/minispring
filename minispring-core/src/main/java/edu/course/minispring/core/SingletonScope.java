package edu.course.minispring.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 单例作用域策略（框架策略模式实现一）。
 * 同一容器内同一 Bean 名称仅成功创建一次并缓存对外暴露对象；若创建或初始化失败，绝不写入缓存。
 */
public class SingletonScope implements Scope {

    private final Map<String, Object> singletonCache = new LinkedHashMap<>();

    @Override
    public ScopeType getScopeType() {
        return ScopeType.SINGLETON;
    }

    @Override
    public Object get(String beanName, ObjectFactory<?> objectFactory) {
        Objects.requireNonNull(beanName, "beanName must not be null");
        Objects.requireNonNull(objectFactory, "objectFactory must not be null");
        if (singletonCache.containsKey(beanName)) {
            return singletonCache.get(beanName);
        }
        Object exposedObject = objectFactory.getObject();
        singletonCache.put(beanName, exposedObject);
        return exposedObject;
    }

    public boolean contains(String beanName) {
        return singletonCache.containsKey(beanName);
    }

    @Override
    public void clear() {
        singletonCache.clear();
    }
}
