package edu.course.minispring.aop;

/**
 * 方法拦截器接口（框架责任链模式）。
 * 成员 2 实现 LoggingInterceptor（外层）与 TimingInterceptor（内层）。
 */
public interface MethodInterceptor {

    Object invoke(MethodInvocation invocation) throws Throwable;
}
