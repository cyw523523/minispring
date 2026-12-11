package edu.course.minispring.aop;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Objects;

/**
 * 单次代理方法调用的责任链推进载体（责任链模式）。
 *
 * <p>语义约束（任务书 §3.2）：
 * <ul>
 *   <li>每次代理调用都必须新建本类实例，{@link #proceed()} 按拦截器链顺序推进；</li>
 *   <li>链尾一次性执行目标方法，且目标方法在单次调用中只能执行一次；</li>
 *   <li>目标方法抛出的运行时异常原样向调用方传播，不做任何包装。</li>
 * </ul>
 *
 * <p>可观察轨迹：链尾执行目标方法前写入 {@link InvocationPhase#TARGET}，
 * 与 {@link LoggingInterceptor}、{@link TimingInterceptor} 写入的阶段共同构成
 * {@code LOG_ENTER -> TIMER_START -> TARGET -> TIMER_END -> LOG_EXIT} 固定顺序。
 */
public class DefaultMethodInvocation implements MethodInvocation {

    private final Object target;
    private final Method method;
    private final Object[] arguments;
    private final List<MethodInterceptor> interceptors;
    private final InvocationRecorder recorder;

    /** 责任链游标：指向下一个待执行的拦截器下标。 */
    private int cursor;
    /** 目标方法是否已被执行，用于保证单次调用中目标方法只执行一次。 */
    private boolean targetInvoked;

    public DefaultMethodInvocation(
            Object target,
            Method method,
            Object[] arguments,
            List<MethodInterceptor> interceptors,
            InvocationRecorder recorder
    ) {
        this.target = Objects.requireNonNull(target, "target must not be null");
        this.method = Objects.requireNonNull(method, "method must not be null");
        this.arguments = (arguments == null) ? new Object[0] : arguments.clone();
        this.interceptors = List.copyOf(Objects.requireNonNull(interceptors, "interceptors must not be null"));
        this.recorder = Objects.requireNonNull(recorder, "recorder must not be null");
    }

    @Override
    public Object getTarget() {
        return target;
    }

    @Override
    public Method getMethod() {
        return method;
    }

    @Override
    public Object[] getArguments() {
        return arguments.clone();
    }

    @Override
    public Object proceed() throws Throwable {
        if (cursor < interceptors.size()) {
            MethodInterceptor interceptor = interceptors.get(cursor++);
            return interceptor.invoke(this);
        }
        if (targetInvoked) {
            throw new IllegalStateException(
                    "proceed() must be consumed once per invocation, but target method ["
                            + method.getName() + "] of [" + target.getClass().getName() + "] was already invoked");
        }
        targetInvoked = true;
        recorder.record(InvocationEvent.of(
                InvocationPhase.TARGET, target.getClass().getName(), method.getName()));
        return invokeTargetMethod(target, method, arguments);
    }

    /**
     * 直接调用目标方法：解包 {@link InvocationTargetException}，使业务异常原样传播；
     * 同时解除「实现类本身非 public 导致的可访问性限制」，仅对已由 {@code @Monitored} 标记的 public 方法生效。
     *
     * <p>未标注 {@code @Monitored} 的方法由代理直接放行时复用本方法，保证异常语义与直接调用完全一致。
     */
    static Object invokeTargetMethod(Object target, Method method, Object[] arguments) throws Throwable {
        boolean targetClassPublic = Modifier.isPublic(target.getClass().getModifiers());
        if (!targetClassPublic || !method.canAccess(target)) {
            method.trySetAccessible();
        }
        try {
            return method.invoke(target, (arguments == null) ? new Object[0] : arguments);
        } catch (InvocationTargetException e) {
            throw e.getTargetException();
        }
    }
}
