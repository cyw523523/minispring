package edu.course.minispring.tests;

import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.aop.InvocationPhase;
import edu.course.minispring.aop.InvocationRecorder;
import edu.course.minispring.aop.JdkProxyFactory;
import edu.course.minispring.core.ContextState;
import edu.course.minispring.core.DirectoryComponentScanner;
import edu.course.minispring.core.MiniApplicationContext;
import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.exception.BeanCreationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 成员 2 验收用例（合龙验证）：JdkProxyFactory 经 MiniApplicationContext 装配后，
 * 「对外暴露代理、对内保留原始目标」的契约仍然成立（任务书 §3.2 最后一条）。
 *
 * <p>本用例使用容器三参构造器显式注入 {@link JdkProxyFactory}，不依赖
 * {@code MiniApplicationContext()} 默认构造器中的占位实现，避免越过 1 号的文件所有权。
 */
public class AopContainerIntegrationTest {

    private static final AtomicInteger DESTROY_COUNT = new AtomicInteger();

    @BeforeEach
    void resetCounters() {
        DESTROY_COUNT.set(0);
    }

    public interface BookingPort {
        String book(String seat);

        int bookedCount();
    }

    public static class BookingService implements BookingPort {

        private final List<String> booked = new ArrayList<>();

        private boolean initialized;

        public BookingService() {
        }

        @Init
        public void init() {
            initialized = true;
        }

        @Destroy
        public void destroy() {
            DESTROY_COUNT.incrementAndGet();
        }

        @Monitored
        @Override
        public String book(String seat) {
            booked.add(seat);
            return "booked:" + seat;
        }

        @Override
        public int bookedCount() {
            return booked.size();
        }

        public boolean isInitialized() {
            return initialized;
        }
    }

    private static MiniApplicationContext contextWith(InvocationRecorder recorder) {
        return new MiniApplicationContext(recorder, new JdkProxyFactory(recorder), new DirectoryComponentScanner());
    }

    @Test
    @DisplayName("T09-集成: 容器对外暴露 JDK 代理，@Monitored 方法产生固定顺序轨迹，未标注方法零轨迹")
    void containerExposesProxyAndTracesMonitoredCall() {
        InvocationRecorder recorder = new InvocationRecorder();
        try (MiniApplicationContext ctx = contextWith(recorder)) {
            ctx.register("booking", BookingService.class, ScopeType.SINGLETON);
            ctx.start();

            BookingPort port = ctx.getBean(BookingPort.class);
            assertTrue(Proxy.isProxyClass(port.getClass()), "容器对外暴露的必须是 JDK 动态代理");

            assertEquals("booked:A1", port.book("A1"));
            assertEquals(
                    List.of(InvocationPhase.LOG_ENTER, InvocationPhase.TIMER_START,
                            InvocationPhase.TARGET, InvocationPhase.TIMER_END, InvocationPhase.LOG_EXIT),
                    recorder.getPhases()
            );

            recorder.clear();
            assertEquals(1, port.bookedCount());
            assertTrue(recorder.getPhases().isEmpty(), "未标注方法必须直接放行");
        }
    }

    @Test
    @DisplayName("T09-集成-Ext: 已代理 Bean 按实现类类型获取必须明确报错，且 @Destroy 作用于原始目标对象")
    void proxiedBeanRejectsConcreteTypeLookupAndDestroysRawTarget() {
        InvocationRecorder recorder = new InvocationRecorder();
        MiniApplicationContext ctx = contextWith(recorder);
        ctx.register("booking", BookingService.class, ScopeType.SINGLETON);
        ctx.start();

        BookingPort viaInterface = ctx.getBean(BookingPort.class);
        assertSame(viaInterface, ctx.getBean("booking"), "singleton 名称获取应复用同一代理实例");

        BeanCreationException ex = assertThrows(
                BeanCreationException.class,
                () -> ctx.getBean(BookingService.class),
                "按具体实现类请求已代理 Bean 必须抛明确异常"
        );
        assertTrue(ex.getMessage().contains(BookingService.class.getName()));

        // 容器保存的 @Destroy 目标必须是原始对象（代理不参与销毁）
        assertEquals(0, DESTROY_COUNT.get());
        ctx.close();
        assertEquals(ContextState.CLOSED, ctx.getState());
        assertEquals(1, DESTROY_COUNT.get(), "close() 必须对原始目标对象执行一次 @Destroy");
    }
}
