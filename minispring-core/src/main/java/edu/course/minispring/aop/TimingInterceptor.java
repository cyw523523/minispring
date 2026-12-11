package edu.course.minispring.aop;

import java.util.Objects;

/**
 * 耗时拦截器（责任链内层，位于 {@link LoggingInterceptor} 之后、目标方法之前）：
 * 进入时记录 {@link InvocationPhase#TIMER_START}，并在 {@code finally} 中记录
 * {@link InvocationPhase#TIMER_END} 与实际耗时（纳秒）。
 *
 * <p>异常语义：业务运行时异常原样向调用方传播，计时与结束事件必须仍然落盘（任务书 §3.2）。
 */
public class TimingInterceptor implements MethodInterceptor {

    private final InvocationRecorder recorder;

    public TimingInterceptor(InvocationRecorder recorder) {
        this.recorder = Objects.requireNonNull(recorder, "recorder must not be null");
    }

    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        Objects.requireNonNull(invocation, "invocation must not be null");
        String targetClassName = invocation.getTarget().getClass().getName();
        String methodName = invocation.getMethod().getName();

        recorder.record(InvocationEvent.of(InvocationPhase.TIMER_START, targetClassName, methodName));
        long startNanos = System.nanoTime();
        Throwable error = null;
        try {
            return invocation.proceed();
        } catch (Throwable ex) {
            error = ex;
            throw ex;
        } finally {
            long durationNanos = System.nanoTime() - startNanos;
            recorder.record(InvocationEvent.ofDuration(
                    InvocationPhase.TIMER_END, targetClassName, methodName, durationNanos, error));
        }
    }
}
