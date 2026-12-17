package edu.course.minispring.tests;

import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.aop.InvocationRecorder;
import edu.course.minispring.aop.JdkProxyFactory;
import edu.course.minispring.core.ContextState;
import edu.course.minispring.core.DirectoryComponentScanner;
import edu.course.minispring.core.MiniApplicationContext;
import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.exception.CircularDependencyException;
import edu.course.minispring.core.exception.MiniSpringException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 成员 2 交叉红队审查用例：针对成员 1 的 IoC 内核（TASKS.md 红队任务）。
 *
 * <p>三个必查的刁钻场景：
 * <ol>
 *   <li>创建失败绝不进入单例缓存（构造器失败、@Init 失败、依赖链失败三种入口）；</li>
 *   <li>循环依赖检测后创建标记复位，后续正常 Bean 与再次触发环路的报错均不受污染；</li>
 *   <li>部分单例的 @Destroy 抛异常时，仍按初始化逆序继续清理其余单例并汇总上报。</li>
 * </ol>
 * 另附代理 / 原始目标分离下的生命周期验证（@Init / @Destroy 只作用于原始对象）。
 *
 * <p>批准结论之外的边界发现（包内可见实现类的可访问性、代理创建失败时的 @Init 泄漏）
 * 不写成断言，避免把缺陷固化为期望行为，已在审查消息中单独报告给成员 1。
 */
public class IocRedTeamAdversarialTest {

    private static final AtomicInteger CTOR_ATTEMPTS = new AtomicInteger();
    private static final AtomicInteger INIT_ATTEMPTS = new AtomicInteger();
    private static final AtomicInteger CHAIN_A_CTOR_CALLS = new AtomicInteger();
    private static final List<String> EVENTS = new ArrayList<>();

    @BeforeEach
    void resetState() {
        CTOR_ATTEMPTS.set(0);
        INIT_ATTEMPTS.set(0);
        CHAIN_A_CTOR_CALLS.set(0);
        EVENTS.clear();
    }

    // ---------- 构造器首次失败 ----------

    public static class FlakyCtorBean {
        public FlakyCtorBean() {
            if (CTOR_ATTEMPTS.incrementAndGet() == 1) {
                throw new IllegalStateException("ctor boom");
            }
        }

        @Destroy
        public void destroy() {
            EVENTS.add("flakyCtor:destroy");
        }
    }

    // ---------- @Init 首次失败 ----------

    public static class FlakyInitBean {
        public FlakyInitBean() {
        }

        @Init
        public void init() {
            if (INIT_ATTEMPTS.incrementAndGet() == 1) {
                throw new IllegalStateException("init boom");
            }
            EVENTS.add("flakyInit:init");
        }

        @Destroy
        public void destroy() {
            EVENTS.add("flakyInit:destroy");
        }
    }

    // ---------- 依赖链：A 依赖 FlakyInitBean ----------

    public static class ChainA {
        private final FlakyInitBean dependency;

        public ChainA(FlakyInitBean dependency) {
            this.dependency = dependency;
            CHAIN_A_CTOR_CALLS.incrementAndGet();
        }

        public FlakyInitBean dependency() {
            return dependency;
        }

        @Destroy
        public void destroy() {
            EVENTS.add("chainA:destroy");
        }
    }

    // ---------- 跨作用域循环：prototype <-> singleton ----------

    public static class ProtoNode {
        public ProtoNode(SingleNode singleton) {
        }
    }

    public static class SingleNode {
        public SingleNode(ProtoNode proto) {
        }
    }

    public static class HealthyBean {
    }

    // ---------- 销毁失败的三个单例 ----------

    public static class DestroyA {
        @Destroy
        public void destroy() {
            EVENTS.add("a:destroy");
        }
    }

    public static class DestroyB {
        @Destroy
        public void destroy() {
            EVENTS.add("b:destroy");
            throw new IllegalStateException("b boom");
        }
    }

    public static class DestroyC {
        @Destroy
        public void destroy() {
            EVENTS.add("c:destroy");
            throw new IllegalStateException("c boom");
        }
    }

    // ---------- 代理 + 生命周期 ----------

    public interface SvcPort {
        String call();
    }

    public static class SvcImpl implements SvcPort {
        @Init
        public void init() {
            EVENTS.add("svc:init");
        }

        @Destroy
        public void destroy() {
            EVENTS.add("svc:destroy");
        }

        @Monitored
        @Override
        public String call() {
            EVENTS.add("svc:call");
            return "ok";
        }
    }

    // ---------- 用例 ----------

    @Test
    @DisplayName("红队(2-1): 构造器抛异常时失败实例绝不入单例缓存，重试成功且只缓存最终实例")
    void constructorFailureIsNeverCachedAndRetrySucceeds() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.register("flakyCtor", FlakyCtorBean.class, ScopeType.SINGLETON);
        ctx.start();

        assertThrows(BeanCreationException.class, () -> ctx.getBean("flakyCtor"));

        Object second = ctx.getBean("flakyCtor");
        Object third = ctx.getBean("flakyCtor");
        assertNotNull(second);
        assertSame(second, third, "重试成功后必须缓存同一个实例");
        assertEquals(2, CTOR_ATTEMPTS.get(), "失败那次不得被当作已创建");
        ctx.close();
        assertEquals(List.of("flakyCtor:destroy"), EVENTS, "只有成功创建的实例参与销毁");
    }

    @Test
    @DisplayName("红队(2-2): @Init 抛异常时不入缓存、不登记销毁，重试成功后只销毁最终实例")
    void initFailureIsNotCachedAndOnlySuccessfulInstanceIsDestroyed() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.register("flakyInit", FlakyInitBean.class, ScopeType.SINGLETON);
        ctx.start();

        assertThrows(BeanCreationException.class, () -> ctx.getBean("flakyInit"));

        Object first = ctx.getBean("flakyInit");
        assertSame(first, ctx.getBean("flakyInit"));
        assertEquals(2, INIT_ATTEMPTS.get(), "@Init 应被重试一次");

        ctx.close();
        assertEquals(List.of("flakyInit:init", "flakyInit:destroy"), EVENTS,
                "失败实例不得进入销毁栈，最终存活实例恰好销毁一次");
    }

    @Test
    @DisplayName("红队(2-3): 构造器依赖链(@Init 失败)不污染创建标记，重试成功且销毁顺序严格逆序")
    void dependencyInitFailureLeavesCreationStateClean() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.register("flakyInit", FlakyInitBean.class, ScopeType.SINGLETON);
        ctx.register("chainA", ChainA.class, ScopeType.SINGLETON);
        ctx.start();

        // 首次请求 chainA：依赖 flakyInit 的 @Init 失败，chainA 本身不应被实例化
        assertThrows(BeanCreationException.class, () -> ctx.getBean("chainA"));
        assertEquals(0, CHAIN_A_CTOR_CALLS.get(), "依赖失败时不得继续构造上层 Bean");

        ChainA a = ctx.getBean(ChainA.class);
        assertSame(a, ctx.getBean("chainA"), "成功创建后为同一单例");
        assertEquals(1, CHAIN_A_CTOR_CALLS.get(), "chainA 只成功构造一次");
        assertEquals(2, INIT_ATTEMPTS.get(), "flakyInit 重试成功");

        ctx.close();
        assertEquals(
                List.of("flakyInit:init", "chainA:destroy", "flakyInit:destroy"),
                EVENTS,
                "销毁必须按成功初始化顺序的逆序进行"
        );
    }

    @Test
    @DisplayName("红队(2-4): 跨作用域循环依赖报错含完整路径，失败后创建标记复位、无关 Bean 与再次触发都不受污染")
    void crossScopeCycleReportsFullPathAndResetsMarkers() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.register("proto", ProtoNode.class, ScopeType.PROTOTYPE);
        ctx.register("single", SingleNode.class, ScopeType.SINGLETON);
        ctx.register("healthy", HealthyBean.class, ScopeType.SINGLETON);
        ctx.start();

        CircularDependencyException fromProto = assertThrows(
                CircularDependencyException.class, () -> ctx.getBean("proto"));
        assertEquals(List.of("proto", "single", "proto"), fromProto.getDependencyPath());
        assertTrue(fromProto.getMessage().contains("proto -> single -> proto"));

        // 反向入口同样完整，且首次失败后标记已复位
        CircularDependencyException fromSingle = assertThrows(
                CircularDependencyException.class, () -> ctx.getBean("single"));
        assertEquals(List.of("single", "proto", "single"), fromSingle.getDependencyPath());

        assertNotNull(ctx.getBean("healthy"), "循环依赖失败后无关 Bean 必须仍可创建");
        assertThrows(CircularDependencyException.class, () -> ctx.getBean("proto"),
                "再次触发仍应报环路而不是产生脏状态");

        ctx.close();
        assertTrue(ctx.getState() == ContextState.CLOSED);
    }

    @Test
    @DisplayName("红队(2-5): 部分单例 @Destroy 抛异常仍按逆序继续清理，异常汇总上报且 close 依旧幂等")
    void destroyFailuresContinueReverseCleanupAndAggregate() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.register("a", DestroyA.class, ScopeType.SINGLETON);
        ctx.register("b", DestroyB.class, ScopeType.SINGLETON);
        ctx.register("c", DestroyC.class, ScopeType.SINGLETON);
        ctx.start();

        ctx.getBean("a");
        ctx.getBean("b");
        ctx.getBean("c");

        MiniSpringException ex = assertThrows(MiniSpringException.class, ctx::close);
        assertTrue(ex.getMessage().contains("c boom"), "首个失败（最后创建者）必须出现在汇总消息里");
        assertEquals(1, ex.getSuppressed().length, "第二个销毁异常必须以 suppressed 形式保留");
        assertTrue(ex.getSuppressed()[0].getMessage().contains("b boom"));

        assertEquals(
                List.of("c:destroy", "b:destroy", "a:destroy"),
                EVENTS,
                "即使 c、b 抛异常，a 也必须被清理，且顺序严格为初始化逆序"
        );

        assertEquals(ContextState.CLOSED, ctx.getState());
        EVENTS.clear();
        ctx.close();
        assertTrue(EVENTS.isEmpty(), "close 幂等：第二次调用不得再次触发任何 @Destroy");
    }

    @Test
    @DisplayName("红队(2-6): 代理 Bean 的 @Init / @Destroy 只作用于原始目标，销毁不进入 AOP 拦截链")
    void lifecycleOfProxiedBeanTargetsRawObjectWithoutInterception() {
        InvocationRecorder recorder = new InvocationRecorder();
        try (MiniApplicationContext ctx = new MiniApplicationContext(
                recorder, new JdkProxyFactory(recorder), new DirectoryComponentScanner())) {
            ctx.register("svc", SvcImpl.class, ScopeType.SINGLETON);
            ctx.start();

            SvcPort port = ctx.getBean(SvcPort.class);
            assertTrue(Proxy.isProxyClass(port.getClass()));
            assertEquals(List.of("svc:init"), EVENTS, "@Init 必须在对外暴露代理之前、作用于原始目标");

            assertEquals("ok", port.call());
            assertEquals(5, recorder.getPhases().size(), "业务调用进入拦截链");

            recorder.clear();
            ctx.close();
            assertEquals(List.of("svc:init", "svc:call", "svc:destroy"), EVENTS);
            assertTrue(recorder.getPhases().isEmpty(), "@Destroy 作用于原始目标，不应产生 AOP 轨迹");
        }
    }
}
