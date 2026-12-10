package edu.course.minispring.core;

import edu.course.minispring.aop.ProxyFactory;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.exception.CircularDependencyException;
import edu.course.minispring.core.exception.MiniSpringException;
import edu.course.minispring.core.exception.NoSuchBeanDefinitionException;
import edu.course.minispring.core.exception.NoUniqueBeanDefinitionException;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 默认 BeanFactory 核心实现：负责按需查找、作用域策略分派、构造器依赖注入、
 * 循环依赖检测、@Init/@Destroy 生命周期管理，以及原始目标与代理对象的分离存储。
 */
public class DefaultBeanFactory implements BeanFactory {

    /**
     * 记录已成功初始化的单例条目，显式分离原始目标对象（用于 @Destroy）与对外暴露对象（可能为代理）。
     */
    private record ManagedSingleton(String name, Object rawTarget, Object exposedObject) {
    }

    private final BeanDefinitionRegistry registry;
    private final ProxyFactory proxyFactory;
    private final Map<ScopeType, Scope> scopes;
    private final BeanCreator beanCreator;
    private final LifecycleManager lifecycleManager;

    private final Set<String> beansInCreation = new LinkedHashSet<>();
    private final List<ManagedSingleton> initializedSingletons = new ArrayList<>();

    public DefaultBeanFactory(BeanDefinitionRegistry registry, ProxyFactory proxyFactory) {
        this.registry = Objects.requireNonNull(registry, "registry must not be null");
        this.proxyFactory = Objects.requireNonNull(proxyFactory, "proxyFactory must not be null");
        this.scopes = new EnumMap<>(ScopeType.class);
        registerScope(new SingletonScope());
        registerScope(new PrototypeScope());
        this.lifecycleManager = new LifecycleManager();
        this.beanCreator = new ReflectiveBeanCreator(this::resolveDependency);
    }

    private void registerScope(Scope scope) {
        this.scopes.put(scope.getScopeType(), scope);
    }

    public BeanDefinitionRegistry getRegistry() {
        return registry;
    }

    public ProxyFactory getProxyFactory() {
        return proxyFactory;
    }

    @Override
    public Object getBean(String name) {
        return resolveBeanByName(name);
    }

    @Override
    public <T> T getBean(Class<T> requiredType) {
        return resolveBeanByType(requiredType);
    }

    private Object resolveBeanByName(String name) {
        if (name == null || name.isBlank()) {
            throw new NoSuchBeanDefinitionException("Bean name must not be null or blank");
        }
        BeanDefinition definition = registry.getBeanDefinition(name);
        Scope scope = scopes.get(definition.scopeType());
        if (scope == null) {
            throw new BeanCreationException("Unsupported scope type: " + definition.scopeType());
        }
        return scope.get(name, () -> createInitializeAndWrap(definition));
    }

    private <T> T resolveBeanByType(Class<T> requiredType) {
        Objects.requireNonNull(requiredType, "requiredType must not be null");
        List<String> candidates = registry.getBeanNamesForType(requiredType);
        if (candidates.isEmpty()) {
            throw new NoSuchBeanDefinitionException("No bean registered for type [" + requiredType.getName() + "]");
        }
        if (candidates.size() > 1) {
            throw new NoUniqueBeanDefinitionException(requiredType, candidates);
        }
        String candidateName = candidates.get(0);
        BeanDefinition definition = registry.getBeanDefinition(candidateName);
        Object exposed = resolveBeanByName(candidateName);
        return castOrThrowIncompatible(candidateName, definition.beanClass(), requiredType, exposed);
    }

    /**
     * 内部构造器依赖解析入口：直接走内部查找，不经过 MetricsBeanFactory，避免递归依赖被计入外部统计。
     */
    private Object resolveDependency(Class<?> requiredType, String qualifierName, String requestingBeanName) {
        if (qualifierName != null) {
            BeanDefinition definition = registry.getBeanDefinition(qualifierName);
            if (!requiredType.isAssignableFrom(definition.beanClass())) {
                throw new BeanCreationException(
                        "Qualified bean [" + qualifierName + "] of class [" + definition.beanClass().getName()
                                + "] is not assignable to parameter type [" + requiredType.getName()
                                + "] required by bean [" + requestingBeanName + "]");
            }
            Object exposed = resolveBeanByName(qualifierName);
            return castOrThrowIncompatible(qualifierName, definition.beanClass(), requiredType, exposed);
        }
        return resolveBeanByType(requiredType);
    }

    private Object createInitializeAndWrap(BeanDefinition definition) {
        String beanName = definition.name();
        if (beansInCreation.contains(beanName)) {
            throw new CircularDependencyException(buildCyclePath(beanName));
        }
        beansInCreation.add(beanName);
        try {
            lifecycleManager.validateLifecycleMethods(beanName, definition.beanClass());
            Object rawTarget = beanCreator.createInstance(definition);
            lifecycleManager.invokeInitMethods(beanName, rawTarget);

            Object exposed = rawTarget;
            if (proxyFactory.requiresProxy(definition.beanClass())) {
                exposed = proxyFactory.createProxy(rawTarget, definition.beanClass());
            }

            if (definition.scopeType() == ScopeType.SINGLETON) {
                initializedSingletons.add(new ManagedSingleton(beanName, rawTarget, exposed));
            }
            return exposed;
        } finally {
            beansInCreation.remove(beanName);
        }
    }

    private List<String> buildCyclePath(String repeatedBeanName) {
        List<String> cycle = new ArrayList<>();
        boolean started = false;
        for (String name : beansInCreation) {
            if (name.equals(repeatedBeanName)) {
                started = true;
            }
            if (started) {
                cycle.add(name);
            }
        }
        cycle.add(repeatedBeanName);
        return cycle;
    }

    private <T> T castOrThrowIncompatible(
            String beanName,
            Class<?> implClass,
            Class<T> requiredType,
            Object exposed
    ) {
        if (!requiredType.isInstance(exposed)) {
            throw new BeanCreationException(
                    "Bean [" + beanName + "] (implementation " + implClass.getName()
                            + ") is exposed as [" + exposed.getClass().getName()
                            + "] and cannot be assigned to requested type [" + requiredType.getName()
                            + "]. If this bean is proxied by JDK dynamic proxy, request or inject it via its business interface.");
        }
        return requiredType.cast(exposed);
    }

    /**
     * 容器关闭时调用一次：按成功初始化顺序的逆序清理所有单例原始目标对象；
     * 单个销毁失败时继续清理其余单例并汇总抛出异常，同时清空单例缓存与目标记录。
     */
    public void destroySingletons() {
        List<ManagedSingleton> toDestroy = new ArrayList<>(initializedSingletons);
        initializedSingletons.clear();
        List<Throwable> errors = new ArrayList<>();
        try {
            for (int i = toDestroy.size() - 1; i >= 0; i--) {
                ManagedSingleton entry = toDestroy.get(i);
                try {
                    lifecycleManager.invokeDestroyMethods(entry.name(), entry.rawTarget());
                } catch (Throwable ex) {
                    errors.add(ex);
                }
            }
        } finally {
            for (Scope scope : scopes.values()) {
                scope.clear();
            }
        }
        if (!errors.isEmpty()) {
            MiniSpringException aggregated = new MiniSpringException(
                    "Encountered " + errors.size() + " error(s) during singleton destruction: "
                            + errors.get(0).getMessage(),
                    errors.get(0));
            for (int i = 1; i < errors.size(); i++) {
                aggregated.addSuppressed(errors.get(i));
            }
            throw aggregated;
        }
    }
}
