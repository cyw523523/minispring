package edu.course.minispring.aop;

import java.lang.reflect.Method;

/**
 * 单次方法调用上下文（责任链推进载体）。每次经代理调用方法都必须创建新的 MethodInvocation 实例。
 */
public interface MethodInvocation {

    Object getTarget();

    Method getMethod();

    Object[] getArguments();

    Object proceed() throws Throwable;
}
