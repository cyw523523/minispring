package edu.course.minispring.tests;

import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.annotation.Qualifier;
import edu.course.minispring.core.MiniApplicationContext;
import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.exception.CircularDependencyException;
import edu.course.minispring.core.exception.MiniSpringException;
import edu.course.minispring.core.exception.NoSuchBeanDefinitionException;
import edu.course.minispring.core.exception.NoUniqueBeanDefinitionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 框架验收测试 T01–T08：显式注册与查找、作用域、构造器依赖注入、循环依赖与生命周期。
 *
 * <p>对应课程第 8 次实验（IoC 与依赖注入）的验收口径：
 * 一次办理必须完成“保存 → 生成回执 → 通知 → 返回”，而本类只验证容器侧语义，
 * 使用与业务无关的最小测试 Bean，避免把业务正确性与框架正确性混为一谈。
 */
public class FrameworkCoreAcceptanceTest {

    private static final AtomicInteger SINGLETON_CTOR = new AtomicInteger();
    private static final AtomicInteger SINGLETON_INIT = new AtomicInteger();
    private static final AtomicInteger PROTOTYPE_CTOR = new AtomicInteger();
    private static final AtomicInteger PROTOTYPE_INIT = new AtomicInteger();
    private static final AtomicInteger PROTOTYPE_DESTROY = new AtomicInteger();
    private static final List<String> LIFECYCLE_EVENTS = new ArrayList<>();

    @BeforeEach
    void resetCounters() {
        SINGLETON_CTOR.set(0);
        SINGLETON_INIT.set(0);
        PROTOTYPE_CTOR.set(0);
        PROTOTYPE_INIT.set(0);
        PROTOTYPE_DESTROY.set(0);
        LIFECYCLE_EVENTS.clear();
        OkDestroyBean.DESTROY_CALLS.set(0);
        BoomDestroyBean.DESTROY_CALLS.set(0);
    }

    // ---------- 最小测试 Bean ----------

    public interface GreetingPort {
        String hello();
    }

    public static class GreetingImpl implements GreetingPort {
        public GreetingImpl() {
            SINGLETON_CTOR.incrementAndGet();
        }

        @Init
        public void init() {
            SINGLETON_INIT.incrementAndGet();
            LIFECYCLE_EVENTS.add("greeting:init");
        }

        @Destroy
        public void destroy() {
            LIFECYCLE_EVENTS.add("greeting:destroy");
        }

        @Override
        public String hello() {
            return "hello";
        }
    }

    public static class AlphaGreeting implements GreetingPort {
        @Override
        public String hello() {
            return "alpha";
        }
    }

    public static class BetaGreeting implements GreetingPort {
        @Override
        public String hello() {
            return "beta";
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

    public static class QualifiedConsumer {
        private final GreetingPort port;

        public QualifiedConsumer(@Qualifier("beta") GreetingPort port) {
            this.port = port;
        }

        public GreetingPort getPort() {
            return port;
        }
    }

    public static class UnrelatedBean {
        public UnrelatedBean() {
        }
    }

    public static class WrongTypeQualifierConsumer {
        public WrongTypeQualifierConsumer(@Qualifier("unrelated") GreetingPort port) {
        }
    }

    public static class GhostQualifierConsumer {
        public GhostQualifierConsumer(@Qualifier("ghost") GreetingPort port) {
        }
    }

    public static class PrototypeToken {
        public PrototypeToken() {
            PROTOTYPE_CTOR.incrementAndGet();
        }

        @Init
        public void init() {
            PROTOTYPE_INIT.incrementAndGet();
        }

        @Destroy
        public void destroy() {
            PROTOTYPE_DESTROY.incrementAndGet();
        }
    }

    public static class CycleA {
        public CycleA(CycleB b) {
        }
    }

    public static class CycleB {
        public CycleB(CycleA a) {
        }
    }

    public static class IndependentBean {
        public IndependentBean() {
        }
    }

    public static class FirstBean {
        @Init
        public void init() {
            LIFECYCLE_EVENTS.add("first:init");
        }

        @Destroy
        public void destroy() {
            LIFECYCLE_EVENTS.add("first:destroy");
        }
    }

    public static class SecondBean {
        @Init
        public void init() {
            LIFECYCLE_EVENTS.add("second:init");
        }

        @Destroy
        public void destroy() {
            LIFECYCLE_EVENTS.add("second:destroy");
        }
    }

    public static class OkDestroyBean {
        static final AtomicInteger DESTROY_CALLS = new AtomicInteger();

        @Destroy
        public void destroy() {
            DESTROY_CALLS.incrementAndGet();
        }
    }

    public static class BoomDestroyBean {
        static final AtomicInteger DESTROY_CALLS = new AtomicInteger();

        @Destroy
        public void destroy() {
            DESTROY_CALLS.incrementAndGet();
            throw new IllegalStateException("destroy boom");
        }
    }

    // ---------- T01 ----------

    @Test
    @DisplayName("T01 注册 Bean 后按名称与业务接口类型均可获取成功")
    void t01_registerThenGetByNameAndByInterfaceType() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("greeting", GreetingImpl.class, ScopeType.SINGLETON);
            ctx.start();

            Object byName = ctx.getBean("greeting");
            assertInstanceOf(GreetingPort.class, byName);

            GreetingPort byType = ctx.getBean(GreetingPort.class);
            assertSame(byName, byType, "同一 singleton 按名称与按类型获取必须返回同一对外对象");
        }
    }

    // ---------- T02 ----------

    @Test
    @DisplayName("T02 singleton 两次获取为同一引用，构造与初始化各执行一次")
    void t02_singletonIsCreatedAndInitializedOnlyOnce() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("greeting", GreetingImpl.class, ScopeType.SINGLETON);
            ctx.start();

            GreetingPort first = ctx.getBean(GreetingPort.class);
            GreetingPort second = ctx.getBean(GreetingPort.class);

            assertSame(first, second);
            assertEquals(1, SINGLETON_CTOR.get(), "singleton 构造器只应执行一次");
            assertEquals(1, SINGLETON_INIT.get(), "singleton @Init 只应执行一次");
        }
    }

    // ---------- T03 ----------

    @Test
    @DisplayName("T03 prototype 两次获取为不同实例，每次均执行初始化")
    void t03_prototypeCreatesNewInstanceAndRunsInitEachTime() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("token", PrototypeToken.class, ScopeType.PROTOTYPE);
            ctx.start();

            PrototypeToken first = ctx.getBean(PrototypeToken.class);
            PrototypeToken second = ctx.getBean(PrototypeToken.class);

            assertNotSame(first, second, "prototype 每次请求必须创建新对象");
            assertEquals(2, PROTOTYPE_CTOR.get());
            assertEquals(2, PROTOTYPE_INIT.get(), "每个 prototype 实例都要完成自己的 @Init");
        }
    }

    // ---------- T04 ----------

    @Test
    @DisplayName("T04 构造器依赖 A(B) 正确解析，singleton 依赖被复用")
    void t04_constructorDependencyIsResolvedAndSingletonDependencyIsReused() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("greeting", GreetingImpl.class, ScopeType.SINGLETON);
            ctx.register("consumer", GreetingConsumer.class, ScopeType.SINGLETON);
            ctx.start();

            GreetingConsumer consumer = ctx.getBean(GreetingConsumer.class);
            GreetingPort greeting = ctx.getBean(GreetingPort.class);

            assertSame(greeting, consumer.getPort(), "注入的 singleton 依赖必须是容器中同一个对象");
            assertEquals(1, SINGLETON_CTOR.get(), "被复用的依赖不能重复构造");
        }
    }

    // ---------- T05 ----------

    @Test
    @DisplayName("T05 两个同类型候选且无 @Qualifier 时报告歧义")
    void t05_twoCandidatesWithoutQualifierReportAmbiguity() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("alpha", AlphaGreeting.class, ScopeType.SINGLETON);
            ctx.register("beta", BetaGreeting.class, ScopeType.SINGLETON);
            ctx.register("consumer", GreetingConsumer.class, ScopeType.SINGLETON);
            ctx.start();

            NoUniqueBeanDefinitionException byType = assertThrows(
                    NoUniqueBeanDefinitionException.class,
                    () -> ctx.getBean(GreetingPort.class));
            assertEquals(2, byType.getCandidateNames().size());

            assertThrows(NoUniqueBeanDefinitionException.class, () -> ctx.getBean(GreetingConsumer.class),
                    "构造器参数解析同样必须报告歧义，而不是随意挑一个或注入 null");
        }
    }

    // ---------- T06 ----------

    @Test
    @DisplayName("T06 @Qualifier 按名称精确选择依赖")
    void t06_qualifierSelectsExactBeanName() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("alpha", AlphaGreeting.class, ScopeType.SINGLETON);
            ctx.register("beta", BetaGreeting.class, ScopeType.SINGLETON);
            ctx.register("qualified", QualifiedConsumer.class, ScopeType.SINGLETON);
            ctx.start();

            QualifiedConsumer consumer = ctx.getBean(QualifiedConsumer.class);
            assertEquals("beta", consumer.getPort().hello());
            assertSame(ctx.getBean("beta"), consumer.getPort());
        }
    }

    @Test
    @DisplayName("T06 @Qualifier 名称不存在时明确失败")
    void t06_qualifierWithUnknownNameFails() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("alpha", AlphaGreeting.class, ScopeType.SINGLETON);
            ctx.register("ghostConsumer", GhostQualifierConsumer.class, ScopeType.SINGLETON);
            ctx.start();

            assertThrows(NoSuchBeanDefinitionException.class, () -> ctx.getBean(GhostQualifierConsumer.class));
        }
    }

    @Test
    @DisplayName("T06 @Qualifier 指定名称存在但类型不兼容时明确失败")
    void t06_qualifierWithIncompatibleTypeFails() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("alpha", AlphaGreeting.class, ScopeType.SINGLETON);
            ctx.register("unrelated", UnrelatedBean.class, ScopeType.SINGLETON);
            ctx.register("wrong", WrongTypeQualifierConsumer.class, ScopeType.SINGLETON);
            ctx.start();

            BeanCreationException ex = assertThrows(BeanCreationException.class,
                    () -> ctx.getBean(WrongTypeQualifierConsumer.class));
            assertTrue(ex.getMessage().contains("unrelated"), "错误信息应指出出问题的 Bean 名称");
        }
    }

    // ---------- T07 ----------

    @Test
    @DisplayName("T07 构造器循环依赖报告完整路径，且创建标记能够复位")
    void t07_circularDependencyReportsPathAndResetsCreationMarker() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("cycleA", CycleA.class, ScopeType.SINGLETON);
            ctx.register("cycleB", CycleB.class, ScopeType.SINGLETON);
            ctx.register("independent", IndependentBean.class, ScopeType.SINGLETON);
            ctx.start();

            CircularDependencyException ex = assertThrows(CircularDependencyException.class,
                    () -> ctx.getBean("cycleA"));
            assertTrue(ex.getMessage().contains("Circular dependency"));
            List<String> path = ex.getDependencyPath();
            assertEquals(3, path.size(), "A -> B -> A 应给出三个节点的完整路径");
            assertEquals(path.get(0), path.get(path.size() - 1), "路径必须首尾闭合");

            assertDoesNotThrow(() -> ctx.getBean("independent"),
                    "循环依赖失败后创建中标记必须复位，否则后续正常创建会被误判");
            assertThrows(CircularDependencyException.class, () -> ctx.getBean("cycleA"),
                    "失败对象不得进入单例缓存，重复请求应再次报告循环依赖");
        }
    }

    // ---------- T08 ----------

    @Test
    @DisplayName("T08 @Init/@Destroy 次数、逆序清理与幂等 close")
    void t08_initDestroyOrderAndIdempotentClose() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.register("first", FirstBean.class, ScopeType.SINGLETON);
        ctx.register("second", SecondBean.class, ScopeType.SINGLETON);
        ctx.start();

        ctx.getBean("first");
        ctx.getBean("second");
        assertEquals(List.of("first:init", "second:init"), LIFECYCLE_EVENTS);

        ctx.close();
        assertEquals(List.of("first:init", "second:init", "second:destroy", "first:destroy"), LIFECYCLE_EVENTS,
                "销毁顺序必须是成功初始化顺序的逆序");

        ctx.close();
        assertEquals(4, LIFECYCLE_EVENTS.size(), "重复 close 不得重复释放单例");
    }

    @Test
    @DisplayName("T08 prototype 不由容器自动销毁")
    void t08_prototypeIsNotDestroyedByContainer() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.register("token", PrototypeToken.class, ScopeType.PROTOTYPE);
        ctx.start();

        ctx.getBean(PrototypeToken.class);
        ctx.getBean(PrototypeToken.class);
        ctx.close();

        assertEquals(0, PROTOTYPE_DESTROY.get(), "容器只负责 singleton 的销毁回调");
    }

    @Test
    @DisplayName("T08 某个 @Destroy 抛异常后仍继续清理其余单例并报告错误")
    void t08_destroyFailureIsIsolatedAndReported() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.register("ok", OkDestroyBean.class, ScopeType.SINGLETON);
        ctx.register("boom", BoomDestroyBean.class, ScopeType.SINGLETON);
        ctx.start();

        ctx.getBean("ok");
        ctx.getBean("boom");

        MiniSpringException ex = assertThrows(MiniSpringException.class, ctx::close);
        assertTrue(ex.getMessage() != null && !ex.getMessage().isBlank(),
                "销毁失败必须汇总上报，而不是静默吞掉");
        assertTrue(ex.getCause() != null || ex.getSuppressed().length > 0,
                "汇总异常应保留最初失败原因，便于定位");

        assertEquals(1, BoomDestroyBean.DESTROY_CALLS.get(), "抛异常的销毁方法确实被执行过");
        assertEquals(1, OkDestroyBean.DESTROY_CALLS.get(), "一个销毁失败不能阻止其余单例继续清理");

        assertDoesNotThrow(ctx::close, "销毁失败后再次 close 仍应保持幂等且不抛二次错误");
    }
}
