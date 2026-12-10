package edu.course.minispring.core;

/**
 * 只读不可变的对外 Bean 访问统计快照。
 * 不变式：totalRequests == successfulRequests + failedRequests。
 */
public record BeanAccessStats(long totalRequests, long successfulRequests, long failedRequests) {

    public static BeanAccessStats empty() {
        return new BeanAccessStats(0L, 0L, 0L);
    }
}
