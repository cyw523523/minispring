package edu.course.minispring.tests;

import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.aop.DefaultMethodInvocation;
import edu.course.minispring.aop.InvocationEvent;
import edu.course.minispring.aop.InvocationPhase;
import edu.course.minispring.aop.InvocationRecorder;
import edu.course.minispring.aop.JdkProxyFactory;
import edu.course.minispring.aop.LoggingInterceptor;
import edu.course.minispring.aop.MethodInvocation;
import edu.course.minispring.aop.TimingInterceptor;
import edu.course.minispring.core.exception.AopProxyException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 成员 2 的单元级验收用例：直接以 {@link JdkProxyFactory} 为单位验证任务书 §3.2。
 *
 * <p>编号与任务书 / 5 号 {@code AopMetricsAcceptanceTest} 对齐：
 * T09 拦截顺序与未标注放行、T10 异常原样传播与 finally 退出、E05 无接口却标注 @Monitored。
 *
 * <p>全部断言基于 {@link InvocationRecorder} 记录的结构化轨迹与可观察替身，
 * 不使用 {@code System.out.println} 作为验证手段（AGENTS.md 第 1.6 条）。
 */
public class AopInterceptorChainTest {

    /** T09 夹具：一个标注增强方法 + 一个未标注方法。 */
    public interface Greeting {
        String greet(String name);

        int recordedCallCount();
    }

    public static class GreetingService implements Greeting {

        private final List<String> calls = new ArrayList<>();

        @Monitored
        @Override
        public String greet(String name) {
            calls.add(name);
            return "hello " + name;
        }

        @Override
        public int recordedCallCount() {
            return calls.size();
        }
    }

    /** T10 夹具：目标方法抛出同一个异常实例，用于验证「原样传播、绝不包装」。 */
    public interface ExplodingPort {
        String explode();
    }

    public static class ExplodingService implements ExplodingPort {

        private final IllegalStateException failure = new IllegalStateException("target boom");

        @Monitored
        @Override
        public String explode() {
            throw failure;
        }
    }

    /** E05 夹具：标注了 @Monitored 却未实现任何业务接口。 */
    public static class InterfaceLessService {
        @Monitored
        public String serve() {
            return "serve";
        }
    }

    @Test
    @DisplayName("T09: 标注 @Monitored 的方法经 JDK 接口代理产生 log-enter/timer-start/target/timer-end/log-exit 固定顺序，目标仅执行一次")
    void t09FixedInterceptorOrderAndSingleTargetInvocation() {
        InvocationRecorder recorder = new InvocationRecorder();
        GreetingService target = new GreetingService();
        Greeting proxy = (Greeting) new JdkProxyFactory(recorder).createProxy(target, GreetingService.class);

        assertTrue(Proxy.isProxyClass(proxy.getClass()), "必须由 JDK 动态代理生成");
        assertEquals("hello ada", proxy.greet("ada"));

        assertEquals(
                List.of(InvocationPhase.LOG_ENTER, InvocationPhase.TIMER_START,
                        InvocationPhase.TARGET, InvocationPhase.TIMER_END, InvocationPhase.LOG_EXIT),
                recorder.getPhases(),
                "拦截器顺序必须固定为 Logging(外层) -> Timing(内层) -> 目标方法"
        );

        assertEquals(1, target.recordedCallCount(), "目标方法在一次代理调用中只能执行一次");

        List<InvocationEvent> events = recorder.getEvents();
        assertEquals(GreetingService.class.getName(), events.get(0).targetClassName());
        assertEquals("greet", events.get(0).methodName());
        InvocationEvent timerEnd = events.get(3);
        assertTrue(timerEnd.durationNanos() >= 0L, "TIMER_END 必须记录真实耗时");
        assertNull(timerEnd.error(), "正常返回时 TIMER_END 不得携带异常");
        assertNull(events.get(4).error(), "正常返回时 LOG_EXIT 不得携带异常");

        // 第二次调用必须产生一套全新轨迹（每次调用都新建 MethodInvocation，不复用推进状态）
        recorder.clear();
        assertEquals("hello grace", proxy.greet("grace"));
        assertEquals(5, recorder.getPhases().size());
        assertEquals(2, target.recordedCallCount());
    }

    @Test
    @DisplayName("T09: 未标注 @Monitored 的方法直接放行，不触发任何拦截器且不产生轨迹")
    void t09UnmonitoredMethodBypassesAllInterceptors() {
        InvocationRecorder recorder = new InvocationRecorder();
        GreetingService target = new GreetingService();
        Greeting proxy = (Greeting) new JdkProxyFactory(recorder).createProxy(target, GreetingService.class);

        proxy.greet("ada");
        recorder.clear();

        assertEquals(1, proxy.recordedCallCount(), "未标注方法必须真实执行目标逻辑");
        assertTrue(recorder.getPhases().isEmpty(), "未标注 @Monitored 的方法不得触发拦截器");
    }

    @Test
    @DisplayName("T10: 业务方法抛出运行时异常时原样传播，且两层拦截器均通过 finally 完成退出与计时")
    void t10RuntimeExceptionPropagatesUnchangedWhileFinallyBlocksStillRun() {
        InvocationRecorder recorder = new InvocationRecorder();
        ExplodingService target = new ExplodingService();
        ExplodingPort proxy = (ExplodingPort) new JdkProxyFactory(recorder).createProxy(target, ExplodingService.class);

        IllegalStateException thrown = assertThrows(IllegalStateException.class, proxy::explode);
        assertSame(expectedFailureOf(target), thrown, "业务异常必须原样传播，不得被包装成其他异常");

        assertEquals(
                List.of(InvocationPhase.LOG_ENTER, InvocationPhase.TIMER_START,
                        InvocationPhase.TARGET, InvocationPhase.TIMER_END, InvocationPhase.LOG_EXIT),
                recorder.getPhases(),
                "异常路径下 TIMER_END 与 LOG_EXIT 仍必须由 finally 写入"
        );
        List<InvocationEvent> events = recorder.getEvents();
        assertSame(thrown, events.get(3).error(), "TIMER_END 必须携带原始异常");
        assertSame(thrown, events.get(4).error(), "LOG_EXIT 必须携带原始异常");
    }

    private static Throwable expectedFailureOf(ExplodingService target) {
        try {
            target.explode();
            return null;
        } catch (RuntimeException ex) {
            return ex;
        }
    }

    @Test
    @DisplayName("E05: 类中存在 @Monitored 方法却未实现任何接口时抛 AopProxyException")
    void e05MonitoredWithoutInterfaceThrowsAopProxyException() {
        JdkProxyFactory factory = new JdkProxyFactory(new InvocationRecorder());
        InterfaceLessService target = new InterfaceLessService();

        assertTrue(factory.requiresProxy(InterfaceLessService.class), "存在 @Monitored 方法即需要代理");
        AopProxyException ex = assertThrows(
                AopProxyException.class,
                () -> factory.createProxy(target, InterfaceLessService.class)
        );
        assertTrue(ex.getMessage().contains(InterfaceLessService.class.getName()));
        assertTrue(ex.getMessage().contains("interface"));
    }

    @Test
    @DisplayName("T09: 无 @Monitored 方法时不要求代理；Object 方法委托原始目标且不进入拦截链")
    void t09UnmonitoredClassAndObjectMethods() {
        InvocationRecorder recorder = new InvocationRecorder();
        JdkProxyFactory factory = new JdkProxyFactory(recorder);

        assertFalse(factory.requiresProxy(Greeting.class), "接口本身不承载 @Monitored，不构成代理依据");

        Greeting proxy = (Greeting) factory.createProxy(new GreetingService(), GreetingService.class);
        assertTrue(proxy.toString().contains("GreetingService"), "toString 必须委托原始目标");
        assertTrue(recorder.getPhases().isEmpty(), "Object 方法不得进入拦截链");
    }

    @Test
    @DisplayName("T09 补充: 责任链上下文对单次调用只允许消费一次，防止目标方法重复执行")
    void t09ExtraProceedConsumedOnceOnly() throws Throwable {
        InvocationRecorder recorder = new InvocationRecorder();
        GreetingService target = new GreetingService();
        Method method = GreetingService.class.getMethod("greet", String.class);

        MethodInvocation invocation = new DefaultMethodInvocation(
                target,
                method,
                new Object[]{"ada"},
                List.of(new LoggingInterceptor(recorder), new TimingInterceptor(recorder)),
                recorder
        );

        assertEquals("hello ada", invocation.proceed());
        assertThrows(IllegalStateException.class, invocation::proceed, "重复 proceed 不得再次执行目标方法");
        assertEquals(1, target.recordedCallCount());
        assertEquals(5, recorder.getPhases().size(), "重复 proceed 不得产生额外轨迹");
    }
}
