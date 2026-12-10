package edu.course.minispring.core;

import edu.course.minispring.aop.InvocationRecorder;
import edu.course.minispring.aop.NoOpProxyFactory;
import edu.course.minispring.aop.ProxyFactory;
import edu.course.minispring.core.exception.ContainerStateException;
import edu.course.minispring.metrics.MetricsBeanFactory;

import java.util.Objects;

/**
 * MiniSpring 容器对外统一入口（框架外观模式），实现 AutoCloseable。
 *
 * <p>已冻结公开 API：
 * - register(String, Class, ScopeType)
 * - scan(String)  [进阶选做入口，仅允许 NEW 状态]
 * - start()
 * - getBean(String)
 * - getBean(Class)
 * - close()       [幂等]
 * - getBeanAccessStats()
 */
public class MiniApplicationContext implements AutoCloseable {

    private final BeanDefinitionRegistry registry;
    private final InvocationRecorder invocationRecorder;
    private final DefaultBeanFactory defaultBeanFactory;
    private final MetricsBeanFactory metricsBeanFactory;
    private final ComponentScanner componentScanner;

    private ContextState state = ContextState.NEW;

    public MiniApplicationContext() {
        this(new InvocationRecorder());
    }

    public MiniApplicationContext(InvocationRecorder invocationRecorder) {
        // TODO(成员 1 & 2 合龙时): 将 NoOpProxyFactory 替换为 new JdkProxyFactory(invocationRecorder)，
        // 并按需接入 DirectoryComponentScanner
        this(invocationRecorder, new NoOpProxyFactory(), null);
    }

    public MiniApplicationContext(
            InvocationRecorder invocationRecorder,
            ProxyFactory proxyFactory,
            ComponentScanner componentScanner
    ) {
        this.invocationRecorder = Objects.requireNonNull(invocationRecorder, "invocationRecorder must not be null");
        this.registry = new DefaultBeanDefinitionRegistry();
        this.defaultBeanFactory = new DefaultBeanFactory(this.registry, Objects.requireNonNull(proxyFactory, "proxyFactory must not be null"));
        this.metricsBeanFactory = new MetricsBeanFactory(this.defaultBeanFactory);
        this.componentScanner = componentScanner;
    }

    /**
     * 显式注册 Bean 定义（仅保存元信息，不立即实例化；仅允许 NEW 状态调用）。
     */
    public void register(String name, Class<?> beanClass, ScopeType scopeType) {
        ensureState(ContextState.NEW, "register");
        registry.registerBeanDefinition(new BeanDefinition(name, beanClass, scopeType));
    }

    /**
     * 进阶选做：扫描指定包下编译目录中的 @Component 类并统一写入 BeanDefinitionRegistry（仅允许 NEW 状态调用）。
     */
    public void scan(String basePackage) {
        ensureState(ContextState.NEW, "scan");
        if (componentScanner == null) {
            throw new UnsupportedOperationException("ComponentScanner is not configured yet (TODO: 成员 1 接入)");
        }
        componentScanner.scan(basePackage, registry);
    }

    /**
     * 启动容器（NEW -> RUNNING）。按需创建单例，启动时不预实例化全部 Bean。
     */
    public void start() {
        ensureState(ContextState.NEW, "start");
        this.state = ContextState.RUNNING;
    }

    /**
     * 按精确名称获取 Bean（仅允许 RUNNING 状态调用，经 MetricsBeanFactory 统计对外访问）。
     */
    public Object getBean(String name) {
        ensureState(ContextState.RUNNING, "getBean(String)");
        return metricsBeanFactory.getBean(name);
    }

    /**
     * 按类型获取 Bean（仅允许 RUNNING 状态调用，经 MetricsBeanFactory 统计对外访问）。
     */
    public <T> T getBean(Class<T> requiredType) {
        ensureState(ContextState.RUNNING, "getBean(Class)");
        return metricsBeanFactory.getBean(requiredType);
    }

    /**
     * 返回对外 getBean 访问的只读统计快照（调用本方法不计入访问统计）。
     */
    public BeanAccessStats getBeanAccessStats() {
        return metricsBeanFactory.getStats();
    }

    public ContextState getState() {
        return state;
    }

    public InvocationRecorder getInvocationRecorder() {
        return invocationRecorder;
    }

    /**
     * 暴露只读视图检查已注册定义数量（仅供诊断与测试使用）。
     */
    public BeanDefinitionRegistry getRegistry() {
        return registry;
    }

    /**
     * 幂等关闭容器：重复调用 close() 时，单例资源清理仅发生一次。
     */
    @Override
    public void close() {
        if (this.state == ContextState.CLOSED) {
            return;
        }
        ContextState previousState = this.state;
        this.state = ContextState.CLOSED;
        if (previousState == ContextState.RUNNING) {
            defaultBeanFactory.destroySingletons();
        }
    }

    private void ensureState(ContextState expected, String operation) {
        if (this.state != expected) {
            throw new ContainerStateException(
                    "Operation [" + operation + "] is only allowed in state " + expected
                            + ", but current state is " + this.state);
        }
    }
}
