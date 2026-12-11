package edu.course.minispring.aop;

import java.util.Objects;

/**
 * 日志拦截器（责任链外层）：进入时记录 {@link InvocationPhase#LOG_ENTER}，
 * 无论目标方法正常返回还是抛异常，都必须在 {@code finally} 中记录 {@link InvocationPhase#LOG_EXIT}。
 *
 * <p>可观察性通过 {@link InvocationRecorder} 落成结构化事件，不依赖 {@code System.out.println}，
 * 便于 JUnit 5 直接断言固定顺序（任务书 §3.2、AGENTS.md 第 1.6 条）。
 */
public class LoggingInterceptor implements MethodInterceptor {

    private final InvocationRecorder recorder;

    public LoggingInterceptor(InvocationRecorder recorder) {
        this.recorder = Objects.requireNonNull(recorder, "recorder must not be null");
    }

    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        Objects.requireNonNull(invocation, "invocation must not be null");
        String targetClassName = invocation.getTarget().getClass().getName();
        String methodName = invocation.getMethod().getName();

        recorder.record(InvocationEvent.of(InvocationPhase.LOG_ENTER, targetClassName, methodName));
        Throwable error = null;
        try {
            return invocation.proceed();
        } catch (Throwable ex) {
            error = ex;
            throw ex;
        } finally {
            recorder.record(error == null
                    ? InvocationEvent.of(InvocationPhase.LOG_EXIT, targetClassName, methodName)
                    : InvocationEvent.ofDuration(InvocationPhase.LOG_EXIT, targetClassName, methodName, 0L, error));
        }
    }
}
