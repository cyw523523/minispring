package edu.course.minispring.aop;

/**
 * AOP 代理调用的标准可观察阶段，便于测试直接断言固定顺序：
 * LOG_ENTER -> TIMER_START -> TARGET -> TIMER_END -> LOG_EXIT。
 */
public enum InvocationPhase {
    LOG_ENTER,
    TIMER_START,
    TARGET,
    TIMER_END,
    LOG_EXIT
}
