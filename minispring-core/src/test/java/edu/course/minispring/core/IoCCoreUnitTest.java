package edu.course.minispring.core;

import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.annotation.Qualifier;
import edu.course.minispring.aop.InvocationRecorder;
import edu.course.minispring.aop.ProxyFactory;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.exception.BeanDefinitionException;
import edu.course.minispring.core.exception.CircularDependencyException;
import edu.course.minispring.core.exception.ContainerStateException;
import edu.course.minispring.core.exception.MiniSpringException;
import edu.course.minispring.core.exception.NoSuchBeanDefinitionException;
import edu.course.minispring.core.exception.NoUniqueBeanDefinitionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 成员 1（IoC 内核）单元测试：覆盖任务书 T01–T08、核心异常场景以及代理/目标分离契约。
 */
class IoCCoreUnitTest {

    private static final List<String> LIFECYCLE_EVENTS = new ArrayList<>();
    private static final AtomicInteger SINGLETON_CTOR_COUNT = new AtomicInteger();
    private static final AtomicInteger SINGLETON_INIT_COUNT = new AtomicInteger();
    private static final AtomicInteger PROTOTYPE_CTOR_COUNT = new AtomicInteger();
    private static final AtomicInteger PROTOTYPE_INIT_COUNT = new AtomicInteger();
    private static final AtomicInteger PROTOTYPE_DESTROY_COUNT = new AtomicInteger();
    private static final AtomicInteger FLAKY_ATTEMPT = new AtomicInteger();

    @BeforeEach
    void resetStaticCounters() {
        LIFECYCLE_EVENTS.clear();
        SINGLETON_CTOR_COUNT.set(0);
        SINGLETON_INIT_COUNT.set(0);
        PROTOTYPE_CTOR_COUNT.set(0);
        PROTOTYPE_INIT_COUNT.set(0);
        PROTOTYPE_DESTROY_COUNT.set(0);
        FLAKY_ATTEMPT.set(0);
    }

    // ---------- Minimal test beans ----------

    public interface GreetingPort {
        String hello();
    }

    public static class AlphaGreeting implements GreetingPort {
        public AlphaGreeting() {
            SINGLETON_CTOR_COUNT.incrementAndGet();
        }

        @Init
        public void init() {
            SINGLETON_INIT_COUNT.incrementAndGet();
            LIFECYCLE_EVENTS.add("alpha:init");
        }

        @Destroy
        public void destroy() {
            LIFECYCLE_EVENTS.add("alpha:destroy");
        }

        @Override
        public String hello() {
            return "alpha";
        }
    }

    public static class BetaGreeting implements GreetingPort {
        public BetaGreeting() {
        }

        @Override
        public String hello() {
            return "beta";
        }
    }

    public static class PrototypeToken {
        public PrototypeToken() {
            PROTOTYPE_CTOR_COUNT.incrementAndGet();
        }

        @Init
        public void init() {
            PROTOTYPE_INIT_COUNT.incrementAndGet();
        }

        @Destroy
        public void destroy() {
            PROTOTYPE_DESTROY_COUNT.incrementAndGet();
        }
    }

    public static class ConsumerOfGreeting {
        private final GreetingPort port;

        public ConsumerOfGreeting(GreetingPort port) {
            this.port = port;
        }

        public GreetingPort getPort() {
            return port;
        }

        @Init
        public void init() {
            LIFECYCLE_EVENTS.add("consumer:init");
        }

        @Destroy
        public void destroy() {
            LIFECYCLE_EVENTS.add("consumer:destroy");
        }
    }

    public static class SingletonHoldingPrototype {
        private final PrototypeToken token;

        public SingletonHoldingPrototype(PrototypeToken token) {
            this.token = token;
        }

        public PrototypeToken getToken() {
            return token;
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

    public static class MissingQualifierConsumer {
        public MissingQualifierConsumer(@Qualifier("doesNotExist") GreetingPort port) {
        }
    }

    public static class IncompatibleQualifierConsumer {
        public IncompatibleQualifierConsumer(@Qualifier("token") GreetingPort port) {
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

    public static class CycleX {
        public CycleX(CycleY y) {
        }
    }

    public static class CycleY {
        public CycleY(CycleZ z) {
        }
    }

    public static class CycleZ {
        public CycleZ(CycleX x) {
        }
    }

    public static class FailingDestroyBean {
        public FailingDestroyBean() {
        }

        @Init
        public void init() {
            LIFECYCLE_EVENTS.add("failingDestroy:init");
        }

        @Destroy
        public void destroy() {
            LIFECYCLE_EVENTS.add("failingDestroy:destroy");
            throw new IllegalStateException("destroy boom");
        }
    }

    public static class FlakyInitBean {
        public FlakyInitBean() {
        }

        @Init
        public void init() {
            int attempt = FLAKY_ATTEMPT.incrementAndGet();
            if (attempt == 1) {
                throw new IllegalStateException("first init failed");
            }
            LIFECYCLE_EVENTS.add("flaky:init-success");
        }

        @Destroy
        public void destroy() {
            LIFECYCLE_EVENTS.add("flaky:destroy");
        }
    }

    public static class MultiConstructorBean {
        public MultiConstructorBean() {
        }

        public MultiConstructorBean(GreetingPort port) {
        }
    }

    public static class PrivateConstructorBean {
        private PrivateConstructorBean() {
        }
    }

    public static abstract class AbstractBean {
        public AbstractBean() {
        }
    }

    public static class PrimitiveParamBean {
        public PrimitiveParamBean(int count) {
        }
    }

    // ---------- Tests ----------

    @Test
    @DisplayName("T01: 显式注册 Bean 后可按精确名称和业务接口类型获取成功")
    void t01RegisterAndLookupByNameAndInterfaceType() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("alpha", AlphaGreeting.class, ScopeType.SINGLETON);
            ctx.start();

            Object byName = ctx.getBean("alpha");
            GreetingPort byInterface = ctx.getBean(GreetingPort.class);

            assertInstanceOf(GreetingPort.class, byName);
            assertSame(byName, byInterface);
            assertEquals("alpha", byInterface.hello());
        }
    }

    @Test
    @DisplayName("T02: singleton 按需创建，两次获取为同一对象，构造与 @Init 各仅执行一次")
    void t02SingletonLazyCreationAndSingleIdentity() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("alpha", AlphaGreeting.class, ScopeType.SINGLETON);
            ctx.start();

            // 按需创建：start() 后尚未实例化
            assertEquals(0, SINGLETON_CTOR_COUNT.get());
            assertEquals(0, SINGLETON_INIT_COUNT.get());

            GreetingPort first = ctx.getBean(GreetingPort.class);
            GreetingPort second = (GreetingPort) ctx.getBean("alpha");

            assertSame(first, second);
            assertEquals(1, SINGLETON_CTOR_COUNT.get());
            assertEquals(1, SINGLETON_INIT_COUNT.get());
        }
    }

    @Test
    @DisplayName("T03: prototype 每次获取新实例且各执行一次 @Init，容器关闭不销毁 prototype；注入 singleton 时不自动刷新")
    void t03PrototypeDistinctInstancesAndNotDestroyedByContainer() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("token", PrototypeToken.class, ScopeType.PROTOTYPE);
            ctx.register("holder", SingletonHoldingPrototype.class, ScopeType.SINGLETON);
            ctx.start();

            PrototypeToken p1 = ctx.getBean(PrototypeToken.class);
            PrototypeToken p2 = ctx.getBean(PrototypeToken.class);
            assertNotSame(p1, p2);
            assertEquals(2, PROTOTYPE_CTOR_COUNT.get());
            assertEquals(2, PROTOTYPE_INIT_COUNT.get());

            SingletonHoldingPrototype holder1 = ctx.getBean(SingletonHoldingPrototype.class);
            SingletonHoldingPrototype holder2 = ctx.getBean(SingletonHoldingPrototype.class);
            assertSame(holder1, holder2);
            assertSame(holder1.getToken(), holder2.getToken());
            assertNotSame(p1, holder1.getToken());
            assertEquals(3, PROTOTYPE_CTOR_COUNT.get());
        }
        assertEquals(0, PROTOTYPE_DESTROY_COUNT.get(), "Container must not destroy prototype beans");
    }

    @Test
    @DisplayName("T04: 构造器依赖 A(B) 正确解析，singleton 依赖在多处复用同一实例")
    void t04ConstructorInjectionAndSingletonReuse() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("alpha", AlphaGreeting.class, ScopeType.SINGLETON);
            ctx.register("consumer1", ConsumerOfGreeting.class, ScopeType.SINGLETON);
            ctx.register("consumer2", ConsumerOfGreeting.class, ScopeType.PROTOTYPE);
            ctx.start();

            ConsumerOfGreeting c1 = (ConsumerOfGreeting) ctx.getBean("consumer1");
            ConsumerOfGreeting c2 = (ConsumerOfGreeting) ctx.getBean("consumer2");
            GreetingPort direct = ctx.getBean(GreetingPort.class);

            assertSame(direct, c1.getPort());
            assertSame(direct, c2.getPort());
            assertEquals(1, SINGLETON_CTOR_COUNT.get());
        }
    }

    @Test
    @DisplayName("T05: 存在两个同类型候选且无 @Qualifier 时报告歧义错误")
    void t05AmbiguousCandidatesWithoutQualifierThrowNoUnique() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("alpha", AlphaGreeting.class, ScopeType.SINGLETON);
            ctx.register("beta", BetaGreeting.class, ScopeType.SINGLETON);
            ctx.register("consumer", ConsumerOfGreeting.class, ScopeType.SINGLETON);
            ctx.start();

            NoUniqueBeanDefinitionException typeEx = assertThrows(
                    NoUniqueBeanDefinitionException.class,
                    () -> ctx.getBean(GreetingPort.class)
            );
            assertEquals(List.of("alpha", "beta"), typeEx.getCandidateNames());

            assertThrows(NoUniqueBeanDefinitionException.class, () -> ctx.getBean("consumer"));
        }
    }

    @Test
    @DisplayName("T06: @Qualifier 精确匹配成功；名称不存在或类型不兼容时明确失败")
    void t06QualifierExactMatchMissingAndIncompatibleType() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("alpha", AlphaGreeting.class, ScopeType.SINGLETON);
            ctx.register("beta", BetaGreeting.class, ScopeType.SINGLETON);
            ctx.register("token", PrototypeToken.class, ScopeType.PROTOTYPE);
            ctx.register("qualified", QualifiedConsumer.class, ScopeType.SINGLETON);
            ctx.register("missingQual", MissingQualifierConsumer.class, ScopeType.SINGLETON);
            ctx.register("incompatibleQual", IncompatibleQualifierConsumer.class, ScopeType.SINGLETON);
            ctx.start();

            QualifiedConsumer ok = ctx.getBean(QualifiedConsumer.class);
            assertEquals("beta", ok.getPort().hello());

            assertThrows(NoSuchBeanDefinitionException.class, () -> ctx.getBean("missingQual"));
            assertThrows(BeanCreationException.class, () -> ctx.getBean("incompatibleQual"));
        }
    }

    @Test
    @DisplayName("T07: 检测构造器循环依赖并展示完整路径，失败后创建标记复位不影响后续正常创建")
    void t07CircularDependencyReportsFullPathAndResetsState() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("a", CycleA.class, ScopeType.SINGLETON);
            ctx.register("b", CycleB.class, ScopeType.SINGLETON);
            ctx.register("x", CycleX.class, ScopeType.SINGLETON);
            ctx.register("y", CycleY.class, ScopeType.SINGLETON);
            ctx.register("z", CycleZ.class, ScopeType.SINGLETON);
            ctx.register("alpha", AlphaGreeting.class, ScopeType.SINGLETON);
            ctx.start();

            CircularDependencyException ex2 = assertThrows(
                    CircularDependencyException.class,
                    () -> ctx.getBean("a")
            );
            assertEquals(List.of("a", "b", "a"), ex2.getDependencyPath());
            assertTrue(ex2.getMessage().contains("a -> b -> a"));

            CircularDependencyException ex3 = assertThrows(
                    CircularDependencyException.class,
                    () -> ctx.getBean("x")
            );
            assertEquals(List.of("x", "y", "z", "x"), ex3.getDependencyPath());

            // 复位验证：循环依赖失败后，正常 Bean 仍可成功创建，且再次触发 a 依然报告循环依赖而非残留状态
            GreetingPort alpha = ctx.getBean(GreetingPort.class);
            assertEquals("alpha", alpha.hello());
            assertThrows(CircularDependencyException.class, () -> ctx.getBean("a"));
        }
    }

    @Test
    @DisplayName("T08: @Init/@Destroy 按逆序清理、重复 close 幂等、失败销毁继续清理其余单例、失败初始化不入缓存")
    void t08LifecycleReverseDestroyIdempotentCloseAndFailureIsolation() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.register("alpha", AlphaGreeting.class, ScopeType.SINGLETON);
        ctx.register("consumer", ConsumerOfGreeting.class, ScopeType.SINGLETON);
        ctx.register("flaky", FlakyInitBean.class, ScopeType.SINGLETON);
        ctx.start();

        // 首次初始化 flaky 失败 -> 绝不能进入单例缓存，第二次创建可以成功
        assertThrows(BeanCreationException.class, () -> ctx.getBean("flaky"));
        assertNotNull(ctx.getBean("flaky"));

        // 获取 consumer 时先初始化依赖 alpha，再初始化 consumer
        ctx.getBean(ConsumerOfGreeting.class);

        assertEquals(List.of("flaky:init-success", "alpha:init", "consumer:init"), LIFECYCLE_EVENTS);

        // 逆序销毁：consumer -> alpha -> flaky
        ctx.close();
        assertEquals(
                List.of("flaky:init-success", "alpha:init", "consumer:init",
                        "consumer:destroy", "alpha:destroy", "flaky:destroy"),
                LIFECYCLE_EVENTS
        );

        // 重复 close 幂等，不重复销毁
        ctx.close();
        assertEquals(6, LIFECYCLE_EVENTS.size());
    }

    @Test
    @DisplayName("T08-Ext: 某个单例 @Destroy 抛异常后仍继续清理其余单例并上报错误")
    void t08DestroyFailureContinuesCleaningRemainingSingletons() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.register("alpha", AlphaGreeting.class, ScopeType.SINGLETON);
        ctx.register("failingDestroy", FailingDestroyBean.class, ScopeType.SINGLETON);
        ctx.start();

        ctx.getBean("alpha");
        ctx.getBean("failingDestroy");

        MiniSpringException ex = assertThrows(MiniSpringException.class, ctx::close);
        assertTrue(ex.getMessage().contains("destroy boom"));
        // failingDestroy 先销毁并抛异常，但 alpha 依然完成了清理
        assertEquals(
                List.of("alpha:init", "failingDestroy:init", "failingDestroy:destroy", "alpha:destroy"),
                LIFECYCLE_EVENTS
        );
    }

    @Test
    @DisplayName("EXTRA-EXCEPTIONS: 重复注册、缺失 Bean、多构造器/无公共构造器/抽象类/原始参数、关闭后获取均明确报错")
    void extraExceptionScenarios() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.register("alpha", AlphaGreeting.class, ScopeType.SINGLETON);
        assertThrows(BeanDefinitionException.class, () ->
                ctx.register("alpha", BetaGreeting.class, ScopeType.SINGLETON));

        ctx.register("multi", MultiConstructorBean.class, ScopeType.SINGLETON);
        ctx.register("priv", PrivateConstructorBean.class, ScopeType.SINGLETON);
        ctx.register("abs", AbstractBean.class, ScopeType.SINGLETON);
        ctx.register("iface", GreetingPort.class, ScopeType.SINGLETON);
        ctx.register("prim", PrimitiveParamBean.class, ScopeType.SINGLETON);
        ctx.start();

        assertThrows(NoSuchBeanDefinitionException.class, () -> ctx.getBean("unknown"));
        assertThrows(NoSuchBeanDefinitionException.class, () -> ctx.getBean(PrototypeToken.class));
        assertThrows(BeanCreationException.class, () -> ctx.getBean("multi"));
        assertThrows(BeanCreationException.class, () -> ctx.getBean("priv"));
        assertThrows(BeanCreationException.class, () -> ctx.getBean("abs"));
        assertThrows(BeanCreationException.class, () -> ctx.getBean("iface"));
        assertThrows(BeanCreationException.class, () -> ctx.getBean("prim"));

        ctx.close();
        assertThrows(ContainerStateException.class, () -> ctx.getBean("alpha"));
        assertThrows(ContainerStateException.class, () -> ctx.scan("edu.course.minispring.core.scanfixture"));
    }

    @Test
    @DisplayName("CONTRACT-PROXY-SEPARATION: 容器分别保存原始目标（用于 @Destroy）与对外代理对象，按具体类获取已代理 Bean 报错")
    void proxyAndRawTargetAreStrictlySeparated() {
        ProxyFactory stubJdkProxyFactory = new ProxyFactory() {
            @Override
            public boolean requiresProxy(Class<?> beanClass) {
                return beanClass == AlphaGreeting.class;
            }

            @Override
            public Object createProxy(Object target, Class<?> beanClass) {
                return Proxy.newProxyInstance(
                        beanClass.getClassLoader(),
                        beanClass.getInterfaces(),
                        (proxy, method, args) -> "proxied:" + method.invoke(target, args)
                );
            }
        };

        MiniApplicationContext ctx = new MiniApplicationContext(
                new InvocationRecorder(),
                stubJdkProxyFactory,
                new DirectoryComponentScanner()
        );
        ctx.register("alpha", AlphaGreeting.class, ScopeType.SINGLETON);
        ctx.register("consumer", ConsumerOfGreeting.class, ScopeType.SINGLETON);
        ctx.start();

        GreetingPort byInterface = ctx.getBean(GreetingPort.class);
        assertTrue(Proxy.isProxyClass(byInterface.getClass()));
        assertEquals("proxied:alpha", byInterface.hello());

        ConsumerOfGreeting consumer = ctx.getBean(ConsumerOfGreeting.class);
        assertSame(byInterface, consumer.getPort());

        // 按具体实现类请求已代理 Bean 必须报告清晰的类型错误
        assertThrows(BeanCreationException.class, () -> ctx.getBean(AlphaGreeting.class));

        // close() 时必须调用原始目标对象上的 @Destroy，而非代理对象
        ctx.close();
        assertTrue(LIFECYCLE_EVENTS.contains("alpha:destroy"));
    }
}
