package edu.course.minispring.aop;

import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.core.exception.AopProxyException;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 基于 JDK 动态代理的代理工厂（代理模式 + 责任链装配）。
 *
 * <p>硬性语义（任务书 §3.2）：
 * <ul>
 *   <li>仅实现接口的类可被增强；类中存在 {@code @Monitored} 方法却未实现任何接口时抛 {@link AopProxyException}；</li>
 *   <li>{@code @Monitored} 标注在实现类 public 方法上，通过接口方法映射到实现类方法判断是否增强；
 *       未标注方法直接放行，不触发任何拦截器；</li>
 *   <li>拦截器顺序固定为 {@link LoggingInterceptor}（外层）→ {@link TimingInterceptor}（内层）；</li>
 *   <li>每次代理调用都新建 {@link DefaultMethodInvocation}，目标方法只执行一次。</li>
 * </ul>
 *
 * <p>本工厂全程只使用 {@link java.lang.reflect.Proxy}，不引入 CGLIB、AspectJ 或任何字节码增强库。
 */
public class JdkProxyFactory implements ProxyFactory {

    private final InvocationRecorder recorder;
    private final List<MethodInterceptor> interceptors;

    /** 默认使用独立轨迹记录器，便于在无外部装配时直接使用（例如单元测试）。 */
    public JdkProxyFactory() {
        this(new InvocationRecorder());
    }

    public JdkProxyFactory(InvocationRecorder recorder) {
        this.recorder = Objects.requireNonNull(recorder, "recorder must not be null");
        this.interceptors = List.of(
                new LoggingInterceptor(recorder),
                new TimingInterceptor(recorder)
        );
    }

    public InvocationRecorder getRecorder() {
        return recorder;
    }

    @Override
    public boolean requiresProxy(Class<?> beanClass) {
        Objects.requireNonNull(beanClass, "beanClass must not be null");
        for (Method method : beanClass.getMethods()) {
            if (isMonitored(method)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Object createProxy(Object target, Class<?> beanClass) {
        Objects.requireNonNull(target, "target must not be null");
        Objects.requireNonNull(beanClass, "beanClass must not be null");
        if (!beanClass.isInstance(target)) {
            throw new AopProxyException(
                    "Target instance of [" + target.getClass().getName()
                            + "] is not an instance of declared bean class [" + beanClass.getName() + "]");
        }

        Class<?>[] interfaces = collectInterfaces(beanClass);
        if (interfaces.length == 0) {
            throw new AopProxyException(
                    "Bean class [" + beanClass.getName()
                            + "] declares @Monitored methods but implements no business interface; "
                            + "MiniSpring only supports interface-based JDK dynamic proxy");
        }

        try {
            return Proxy.newProxyInstance(
                    beanClass.getClassLoader(),
                    interfaces,
                    new MonitoredDispatchHandler(target, beanClass, interceptors, recorder)
            );
        } catch (IllegalArgumentException e) {
            throw new AopProxyException(
                    "Failed to create JDK dynamic proxy for [" + beanClass.getName() + "]", e);
        }
    }

    /**
     * 判断是否为需要增强的实现类 public 方法：必须是非接口声明、非 static 的实例方法且标注 {@code @Monitored}。
     */
    private static boolean isMonitored(Method method) {
        return !method.getDeclaringClass().isInterface()
                && !Modifier.isStatic(method.getModifiers())
                && method.isAnnotationPresent(Monitored.class);
    }

    /**
     * 收集目标类及其父类实现的全部业务接口（含父接口），作为 JDK 动态代理的接口集合。
     */
    private static Class<?>[] collectInterfaces(Class<?> beanClass) {
        Set<Class<?>> collected = new LinkedHashSet<>();
        for (Class<?> current = beanClass; current != null && current != Object.class; current = current.getSuperclass()) {
            for (Class<?> candidate : current.getInterfaces()) {
                addInterfaceRecursively(collected, candidate);
            }
        }
        return collected.toArray(new Class<?>[0]);
    }

    private static void addInterfaceRecursively(Set<Class<?>> collected, Class<?> candidate) {
        if (!collected.add(candidate)) {
            return;
        }
        for (Class<?> parent : candidate.getInterfaces()) {
            addInterfaceRecursively(collected, parent);
        }
    }

    /**
     * 代理分派器：把代理收到的接口方法映射回实现类方法，据此决定「增强」还是「直接放行」。
     */
    private static final class MonitoredDispatchHandler implements InvocationHandler {

        private final Object target;
        private final Class<?> beanClass;
        private final List<MethodInterceptor> interceptors;
        private final InvocationRecorder recorder;

        private MonitoredDispatchHandler(
                Object target,
                Class<?> beanClass,
                List<MethodInterceptor> interceptors,
                InvocationRecorder recorder
        ) {
            this.target = target;
            this.beanClass = beanClass;
            this.interceptors = interceptors;
            this.recorder = recorder;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            // Object 方法（equals/hashCode/toString）不属于业务接口契约，直接委托原始目标
            if (method.getDeclaringClass() == Object.class) {
                return DefaultMethodInvocation.invokeTargetMethod(target, method, args);
            }

            Method implementation = resolveImplementationMethod(beanClass, method);
            if (implementation == null || !isMonitored(implementation)) {
                // 未标注 @Monitored：直接放行，不新建 MethodInvocation、不触发任何拦截器
                return DefaultMethodInvocation.invokeTargetMethod(
                        target, (implementation != null) ? implementation : method, args);
            }
            // 每次代理调用新建责任链上下文实例
            return new DefaultMethodInvocation(target, implementation, args, interceptors, recorder).proceed();
        }

        /**
         * 通过接口方法签名在实现类（含父类）中定位真实实现方法，用于判定 {@code @Monitored} 与反射调用。
         */
        private static Method resolveImplementationMethod(Class<?> beanClass, Method interfaceMethod) {
            try {
                return beanClass.getMethod(interfaceMethod.getName(), interfaceMethod.getParameterTypes());
            } catch (NoSuchMethodException e) {
                return null;
            }
        }
    }
}
