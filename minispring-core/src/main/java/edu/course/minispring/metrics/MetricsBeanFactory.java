package edu.course.minispring.metrics;

import edu.course.minispring.core.BeanAccessStats;
import edu.course.minispring.core.BeanFactory;

import java.util.Objects;

/**
 * BeanFactory 访问统计装饰器（框架装饰器模式）。
 *
 * <p>TODO(成员 2)：
 * 1. 统计对外 getBean(String) 与 getBean(Class) 的 totalRequests、successfulRequests、failedRequests；
 * 2. 满足 totalRequests == successfulRequests + failedRequests；
 * 3. 两种外部调用各计一次，绝不因内部委托重复计数；内部递归依赖解析直接走 DefaultBeanFactory，不经本类；
 * 4. 异常原样向外抛出，绝不吞掉异常或改变作用域/代理语义；
 * 5. getStats() 返回不可变 BeanAccessStats 快照且不增加统计计数。
 */
public class MetricsBeanFactory implements BeanFactory {

    private final BeanFactory delegate;

    public MetricsBeanFactory(BeanFactory delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate BeanFactory must not be null");
    }

    @Override
    public Object getBean(String name) {
        // TODO(成员 2): 记录成功/失败次数并原样传播异常
        return delegate.getBean(name);
    }

    @Override
    public <T> T getBean(Class<T> requiredType) {
        // TODO(成员 2): 记录成功/失败次数并原样传播异常（注意不与 getBean(String) 双重计数）
        return delegate.getBean(requiredType);
    }

    public BeanAccessStats getStats() {
        // TODO(成员 2): 返回当前真实统计快照
        return BeanAccessStats.empty();
    }
}
