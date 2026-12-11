package edu.course.minispring.tests;

import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.aop.InvocationPhase;
import edu.course.minispring.aop.InvocationRecorder;
import edu.course.minispring.core.BeanAccessStats;
import edu.course.minispring.core.MiniApplicationContext;
import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.exception.NoSuchBeanDefinitionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 框架验收测试 T09–T13：JDK 接口代理、拦截器责任链、异常传播与访问统计装饰器。
 *
 * <p>轨迹断言依赖 InvocationRecorder 的五个固定阶段：
 * LOG_ENTER → TIMER_START → TARGET → TIMER_END → LOG_EXIT。
 */
public class AopMetricsAcceptanceTest {

    private static final AtomicInteger HELLO_CALLS = new AtomicInteger();
    private static final AtomicInteger FAREWELL_CALLS = new AtomicInteger();
    private static final AtomicInteger FAIL_CALLS = new AtomicInteger();
    private static final IllegalStateException BUSINESS_FAILURE = new IllegalStateException("business boom");

    @BeforeEach
    void resetCounters() {
        HELLO_CALLS.set(0);
        FAREWELL_CALLS.set(0);
        FAIL_CALLS.set(0);
    }

    // ---------- 最小测试 Bean ----------

    public interface GreetingPort {
        String hello();

        String farewell();
    }

    public static class MonitoredGreeting implements GreetingPort {
        @Monitored
        @Override
        public String hello() {
            HELLO_CALLS.incrementAndGet();
            return "hello";
        }

        @Override
        public String farewell() {
            FAREWELL_CALLS.incrementAndGet();
            return "bye";
        }
    }

    public static class GreetingConsumer {
        private final GreetingPort port;

        public GreetingConsumer(GreetingPort port) {
            this.port = port;
        }

        public GreetingPort getPort() {
            return port;
        }
    }

    public interface FailingPort {
        void fail();
    }

    public static class FailingService implements FailingPort {
        @Monitored
        @Override
        public void fail() {
            FAIL_CALLS.incrementAndGet();
            throw BUSINESS_FAILURE;
        }
    }

    public static class Inner {
        public Inner() {
        }
    }

    public static class Outer {
        public Outer(Inner inner) {
        }
    }

    public static class PrototypeToken {
        public PrototypeToken() {
        }
    }

    // ---------- T09 ----------

    @Test
    @DisplayName("T09 监控方法按固定顺序经过两层拦截器，目标只执行一次；未标注方法不拦截")
    void t09_interceptorOrderAndSingleTargetInvocation() {
        InvocationRecorder recorder = new InvocationRecorder();
        try (MiniApplicationContext ctx = new MiniApplicationContext(recorder)) {
            ctx.register("greeting", MonitoredGreeting.class, ScopeType.SINGLETON);
            ctx.start();

            GreetingPort port = ctx.getBean(GreetingPort.class);
            port.hello();

            assertEquals(List.of(
                            InvocationPhase.LOG_ENTER,
                            InvocationPhase.TIMER_START,
                            InvocationPhase.TARGET,
                            InvocationPhase.TIMER_END,
                            InvocationPhase.LOG_EXIT),
                    recorder.getPhases(),
                    "固定顺序：日志外层 → 计时内层 → 目标 → 计时结束 → 日志退出");
            assertEquals(1, HELLO_CALLS.get(), "目标方法在一次调用中只执行一次");

            recorder.clear();
            port.farewell();
            assertEquals(0, recorder.getPhases().size(), "未标注 @Monitored 的方法不运行任何拦截器");
            assertEquals(1, FAREWELL_CALLS.get());
        }
    }

    // ---------- T10 ----------

    @Test
    @DisplayName("T10 目标抛运行时异常时原样传播，计时与日志退出仍通过 finally 执行")
    void t10_runtimeExceptionPropagatesAndFinallyBlocksStillRun() {
        InvocationRecorder recorder = new InvocationRecorder();
        try (MiniApplicationContext ctx = new MiniApplicationContext(recorder)) {
            ctx.register("failing", FailingService.class, ScopeType.SINGLETON);
            ctx.start();

            FailingPort port = ctx.getBean(FailingPort.class);
            IllegalStateException thrown = assertThrows(IllegalStateException.class, port::fail);
            assertSame(BUSINESS_FAILURE, thrown, "业务异常必须原样向调用者传播，不得被包装或吞掉");

            List<InvocationPhase> phases = recorder.getPhases();
            assertEquals(1, FAIL_CALLS.get());
            assertTrue(phases.contains(InvocationPhase.TIMER_END), "异常路径也要结束计时");
            assertTrue(phases.contains(InvocationPhase.LOG_EXIT), "异常路径也要执行日志退出");
            assertTrue(phases.indexOf(InvocationPhase.TIMER_END) < phases.indexOf(InvocationPhase.LOG_EXIT),
                    "退出顺序仍是先内层计时、后外层日志");
        }
    }

    // ---------- T11 ----------

    @Test
    @DisplayName("T11 被增强 Bean 经接口注入后仍走代理；按实现类获取必须明确失败")
    void t11_proxiedBeanIsInjectedAsProxyAndImplementationLookupFails() {
        InvocationRecorder recorder = new InvocationRecorder();
        try (MiniApplicationContext ctx = new MiniApplicationContext(recorder)) {
            ctx.register("greeting", MonitoredGreeting.class, ScopeType.SINGLETON);
            ctx.register("consumer", GreetingConsumer.class, ScopeType.SINGLETON);
            ctx.start();

            GreetingConsumer consumer = ctx.getBean(GreetingConsumer.class);
            assertTrue(Proxy.isProxyClass(consumer.getPort().getClass()),
                    "注入的必须是接口代理，而不是原始实现对象");

            consumer.getPort().hello();
            assertEquals(5, recorder.getPhases().size(), "经其他 Bean 调用同样要触发拦截器");

            assertThrows(BeanCreationException.class, () -> ctx.getBean(MonitoredGreeting.class),
                    "已代理的 Bean 按实现类获取应给出清晰的类型错误");
        }
    }

    // ---------- T12 ----------

    @Test
    @DisplayName("T12 装饰器统计两次成功一次失败，异常不被吞掉且总数守恒")
    void t12_metricsCountSuccessAndFailureWithoutSwallowingExceptions() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("token", PrototypeToken.class, ScopeType.SINGLETON);
            ctx.start();

            Object byName = ctx.getBean("token");
            Object byType = ctx.getBean(PrototypeToken.class);
            assertSame(byName, byType);

            assertThrows(NoSuchBeanDefinitionException.class, () -> ctx.getBean("absent"));

            BeanAccessStats stats = ctx.getBeanAccessStats();
            assertEquals(3, stats.totalRequests());
            assertEquals(2, stats.successfulRequests());
            assertEquals(1, stats.failedRequests());
            assertEquals(stats.totalRequests(), stats.successfulRequests() + stats.failedRequests(),
                    "统计不变式：total = success + failed");

            ctx.getBeanAccessStats();
            assertEquals(3, ctx.getBeanAccessStats().totalRequests(), "读取统计快照本身不计入请求次数");
        }
    }

    // ---------- T13 ----------

    @Test
    @DisplayName("T13 构造器递归解析依赖不增加对外 getBean 统计")
    void t13_recursiveDependencyResolutionIsNotCounted() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("inner", Inner.class, ScopeType.SINGLETON);
            ctx.register("outer", Outer.class, ScopeType.SINGLETON);
            ctx.start();

            ctx.getBean("outer");
            assertEquals(1, ctx.getBeanAccessStats().totalRequests(),
                    "创建 outer 时内部解析 inner 属于框架内部递归，不得计入对外请求");

            ctx.getBean(Inner.class);
            assertEquals(2, ctx.getBeanAccessStats().totalRequests());
            assertEquals(2, ctx.getBeanAccessStats().successfulRequests());
        }
    }

    @Test
    @DisplayName("T13 装饰器不改变作用域语义与代理语义")
    void t13_decoratorKeepsScopeAndProxySemantics() {
        InvocationRecorder recorder = new InvocationRecorder();
        try (MiniApplicationContext ctx = new MiniApplicationContext(recorder)) {
            ctx.register("prototypeToken", PrototypeToken.class, ScopeType.PROTOTYPE);
            ctx.register("greeting", MonitoredGreeting.class, ScopeType.SINGLETON);
            ctx.start();

            PrototypeToken first = ctx.getBean(PrototypeToken.class);
            PrototypeToken second = ctx.getBean(PrototypeToken.class);
            assertNotSame(first, second, "装饰器不得把 prototype 变成 singleton");

            GreetingPort port = ctx.getBean(GreetingPort.class);
            assertTrue(Proxy.isProxyClass(port.getClass()), "装饰器不得破坏代理");
            port.hello();
            assertEquals(5, recorder.getPhases().size());

            assertEquals(3, ctx.getBeanAccessStats().totalRequests());
            assertEquals(3, ctx.getBeanAccessStats().successfulRequests());
        }
    }
}
