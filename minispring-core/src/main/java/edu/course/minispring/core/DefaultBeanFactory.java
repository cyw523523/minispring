package edu.course.minispring.core;

import edu.course.minispring.aop.ProxyFactory;

import java.util.Objects;

/**
 * 默认 BeanFactory 核心实现。
 *
 * <p>TODO(成员 1)：
 * 1. 组合 BeanDefinitionRegistry、Scope 策略映射（SingletonScope / PrototypeScope）、BeanCreator、ProxyFactory；
 * 2. 实现 getBean(String) 与 getBean(Class)（内部递归解析构造器依赖直接调用内部方法，不经 MetricsBeanFactory）；
 * 3. 校验具体类与唯一 public 构造器、按类型/@Qualifier 解析参数、循环依赖路径检测与 try-finally 复位；
 * 4. 执行 @Init 回调；若需增强则调用 ProxyFactory 创建代理；
 * 5. 单例同时保存“原始目标对象”（供 destroySingletons 逆序调用 @Destroy）与“对外对象”（可能是代理）；
 * 6. 创建或初始化失败绝不进入单例缓存；按具体实现类请求已代理 Bean 时抛出清晰的 BeanCreationException；
 * 7. destroySingletons() 按成功初始化顺序的逆序清理所有单例原始目标，单个失败继续清理其余并汇总上报错误。
 */
public class DefaultBeanFactory implements BeanFactory {

    private final BeanDefinitionRegistry registry;
    private final ProxyFactory proxyFactory;

    public DefaultBeanFactory(BeanDefinitionRegistry registry, ProxyFactory proxyFactory) {
        this.registry = Objects.requireNonNull(registry, "registry must not be null");
        this.proxyFactory = Objects.requireNonNull(proxyFactory, "proxyFactory must not be null");
    }

    public BeanDefinitionRegistry getRegistry() {
        return registry;
    }

    public ProxyFactory getProxyFactory() {
        return proxyFactory;
    }

    @Override
    public Object getBean(String name) {
        throw new UnsupportedOperationException("TODO(成员 1): implement DefaultBeanFactory.getBean(String)");
    }

    @Override
    public <T> T getBean(Class<T> requiredType) {
        throw new UnsupportedOperationException("TODO(成员 1): implement DefaultBeanFactory.getBean(Class<T>)");
    }

    /**
     * 容器关闭时调用一次，逆序销毁所有已成功初始化的单例原始目标对象。
     */
    public void destroySingletons() {
        // TODO(成员 1): 按初始化成功顺序的逆序执行 @Destroy，并清空单例缓存与目标列表
    }
}
