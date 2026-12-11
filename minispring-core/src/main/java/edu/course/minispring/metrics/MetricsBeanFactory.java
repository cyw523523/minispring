package edu.course.minispring.metrics;

import edu.course.minispring.core.BeanAccessStats;
import edu.course.minispring.core.BeanFactory;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * BeanFactory 访问统计装饰器（装饰器模式）：以组合方式包装真实 {@link BeanFactory}，
 * 只负责「计数 + 转发」，不改变作用域的创建语义，也不改变代理语义，更不吞掉任何异常。
 *
 * <p>硬性语义（任务书 §3.3）：
 * <ul>
 *   <li>对外 {@code getBean(String)} 与 {@code getBean(Class)} 各计 1 次；</li>
 *   <li>不变式 {@code totalRequests == successfulRequests + failedRequests} 恒成立；</li>
 *   <li>严禁重复计数：{@code getBean(Class)} 委托内部查找时不得再次经过本装饰器，
 *       构造器依赖解析等内部递归也不得计入对外统计；</li>
 *   <li>{@code getStats()} 返回不可变快照，且调用 {@code getStats()} 本身不增加计数。</li>
 * </ul>
 */
public class MetricsBeanFactory implements BeanFactory {

    private final BeanFactory delegate;
    private final AtomicLong totalRequests = new AtomicLong();
    private final AtomicLong successfulRequests = new AtomicLong();
    private final AtomicLong failedRequests = new AtomicLong();

    public MetricsBeanFactory(BeanFactory delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate BeanFactory must not be null");
    }

    public BeanFactory getDelegate() {
        return delegate;
    }

    @Override
    public Object getBean(String name) {
        totalRequests.incrementAndGet();
        try {
            Object bean = delegate.getBean(name);
            successfulRequests.incrementAndGet();
            return bean;
        } catch (RuntimeException | Error ex) {
            failedRequests.incrementAndGet();
            throw ex;
        }
    }

    @Override
    public <T> T getBean(Class<T> requiredType) {
        totalRequests.incrementAndGet();
        try {
            T bean = delegate.getBean(requiredType);
            successfulRequests.incrementAndGet();
            return bean;
        } catch (RuntimeException | Error ex) {
            failedRequests.incrementAndGet();
            throw ex;
        }
    }

    /**
     * 返回当前访问统计的不可变快照；本方法不计入访问统计。
     */
    public BeanAccessStats getStats() {
        return new BeanAccessStats(totalRequests.get(), successfulRequests.get(), failedRequests.get());
    }
}
