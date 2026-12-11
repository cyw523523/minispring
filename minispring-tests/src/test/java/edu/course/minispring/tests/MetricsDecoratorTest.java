package edu.course.minispring.tests;

import edu.course.minispring.aop.NoOpProxyFactory;
import edu.course.minispring.core.BeanAccessStats;
import edu.course.minispring.core.BeanDefinition;
import edu.course.minispring.core.DefaultBeanDefinitionRegistry;
import edu.course.minispring.core.DefaultBeanFactory;
import edu.course.minispring.core.MiniApplicationContext;
import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.exception.NoSuchBeanDefinitionException;
import edu.course.minispring.metrics.MetricsBeanFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 成员 2 验收用例：T12–T13，覆盖 MetricsBeanFactory 装饰器的计数语义与不变式（任务书 §3.3）。
 */
public class MetricsDecoratorTest {

    public interface EchoPort {
        String echo();
    }

    public static class EchoService implements EchoPort {
        @Override
        public String echo() {
            return "echo";
        }
    }

    /** 用于验证「构造器依赖解析不计入对外统计」。 */
    public static class EchoConsumer {
        private final EchoPort port;

        public EchoConsumer(EchoPort port) {
            this.port = port;
        }

        public EchoPort port() {
            return port;
        }
    }

    public static class PrototypeToken {
    }

    private static MetricsBeanFactory freshDecorator() {
        DefaultBeanDefinitionRegistry registry = new DefaultBeanDefinitionRegistry();
        registry.registerBeanDefinition(new BeanDefinition("echo", EchoService.class, ScopeType.SINGLETON));
        registry.registerBeanDefinition(new BeanDefinition("consumer", EchoConsumer.class, ScopeType.SINGLETON));
        registry.registerBeanDefinition(new BeanDefinition("token", PrototypeToken.class, ScopeType.PROTOTYPE));
        return new MetricsBeanFactory(new DefaultBeanFactory(registry, new NoOpProxyFactory()));
    }

    private static void assertStats(MetricsBeanFactory metrics, long total, long success, long failed) {
        BeanAccessStats stats = metrics.getStats();
        assertEquals(total, stats.totalRequests(), "totalRequests");
        assertEquals(success, stats.successfulRequests(), "successfulRequests");
        assertEquals(failed, stats.failedRequests(), "failedRequests");
        assertEquals(
                stats.totalRequests(),
                stats.successfulRequests() + stats.failedRequests(),
                "不变式 totalRequests == successfulRequests + failedRequests"
        );
    }

    @Test
    @DisplayName("T12: 对外 getBean(String) 与 getBean(Class) 各计 1 次，成功计数与不变式正确")
    void t12BothExternalEntryPointsCountExactlyOnce() {
        MetricsBeanFactory metrics = freshDecorator();
        assertStats(metrics, 0, 0, 0);

        assertNotNull(metrics.getBean("echo"));
        assertNotNull(metrics.getBean(EchoPort.class));
        assertStats(metrics, 2, 2, 0);
        assertEquals(2L, metrics.getStats().totalRequests());
    }

    @Test
    @DisplayName("T12-Ext: 失败调用计入 failedRequests 且异常原样抛出，不变式依然成立")
    void t12ExtraFailureCountedAndExceptionRethrown() {
        MetricsBeanFactory metrics = freshDecorator();

        NoSuchBeanDefinitionException ex = assertThrows(
                NoSuchBeanDefinitionException.class,
                () -> metrics.getBean("missing")
        );
        assertTrue(ex.getMessage().contains("missing"), "异常必须原样抛出，不得被吞掉或改写");

        assertStats(metrics, 1, 0, 1);
    }

    @Test
    @DisplayName("T13: getBean(Class) 委托内部查找时不重复计数，一次调用只产生 1 次统计")
    void t13TypeLookupDoesNotDoubleCount() {
        MetricsBeanFactory metrics = freshDecorator();

        metrics.getBean(EchoPort.class);
        assertStats(metrics, 1, 1, 0);
    }

    @Test
    @DisplayName("T13-Ext: 构造器依赖的内部递归解析不计入对外统计")
    void t13ExtraInternalRecursiveResolutionIsNotCounted() {
        MetricsBeanFactory metrics = freshDecorator();

        EchoConsumer consumer = metrics.getBean(EchoConsumer.class);
        assertInstanceOf(EchoService.class, consumer.port());
        assertStats(metrics, 1, 1, 0);
    }

    @Test
    @DisplayName("T13-Ext2: getStats() 返回不可变快照且本身不增加计数")
    void t13ExtraStatsSnapshotIsImmutableAndNotCounted() {
        MetricsBeanFactory metrics = freshDecorator();
        metrics.getBean("echo");

        BeanAccessStats snapshot = metrics.getStats();
        assertEquals(1L, snapshot.totalRequests());

        metrics.getBean("echo");
        assertEquals(1L, snapshot.totalRequests(), "历史快照不得随后续访问而改变");

        assertStats(metrics, 2, 2, 0);
    }

    @Test
    @DisplayName("T13-Ext3: 装饰器不改变作用域语义（singleton 同一实例、prototype 每次新实例）")
    void t13ExtraDecoratorPreservesScopeSemantics() {
        MetricsBeanFactory metrics = freshDecorator();

        assertSame(metrics.getBean("echo"), metrics.getBean("echo"), "singleton 必须保持同一实例");
        assertNotSame(metrics.getBean("token"), metrics.getBean("token"), "prototype 必须每次返回新实例");

        assertStats(metrics, 4, 4, 0);
    }

    @Test
    @DisplayName("T13-Ext4: MiniApplicationContext 对外统计经由装饰器完整暴露")
    void t13ExtraContextExposesDecoratedStats() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("echo", EchoService.class, ScopeType.SINGLETON);
            ctx.start();

            ctx.getBean("echo");
            ctx.getBean(EchoPort.class);
            assertThrows(NoSuchBeanDefinitionException.class, () -> ctx.getBean("missing"));

            assertEquals(new BeanAccessStats(3, 2, 1), ctx.getBeanAccessStats());
        }
    }
}
