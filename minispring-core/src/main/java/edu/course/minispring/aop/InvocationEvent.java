package edu.course.minispring.aop;

/**
 * 单条可观察的 AOP 拦截轨迹记录。
 */
public record InvocationEvent(
        InvocationPhase phase,
        String targetClassName,
        String methodName,
        long durationNanos,
        Throwable error
) {
    public static InvocationEvent of(InvocationPhase phase, String targetClassName, String methodName) {
        return new InvocationEvent(phase, targetClassName, methodName, 0L, null);
    }

    public static InvocationEvent ofDuration(InvocationPhase phase, String targetClassName, String methodName, long durationNanos, Throwable error) {
        return new InvocationEvent(phase, targetClassName, methodName, durationNanos, error);
    }
}
