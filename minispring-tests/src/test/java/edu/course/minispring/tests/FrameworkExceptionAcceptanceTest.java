package edu.course.minispring.tests;

import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.core.MiniApplicationContext;
import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.exception.AopProxyException;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.exception.BeanDefinitionException;
import edu.course.minispring.core.exception.ContainerStateException;
import edu.course.minispring.core.exception.NoSuchBeanDefinitionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 补充异常测试 E01–E05：任务书第 183 行要求从五类错误中至少覆盖两项，本类全部覆盖。
 * 所有断言都基于具体异常类型与可读错误信息，不依赖控制台输出。
 */
public class FrameworkExceptionAcceptanceTest {

    public static class PlainBean {
        public PlainBean() {
        }
    }

    public static class TwoConstructorBean {
        public TwoConstructorBean() {
        }

        public TwoConstructorBean(PlainBean dependency) {
        }
    }

    public interface MissingDependencyPort {
        void run();
    }

    public static class NeedsMissingDependency {
        public NeedsMissingDependency(MissingDependencyPort port) {
        }
    }

    public static class MonitoredWithoutInterface {
        @Monitored
        public void work() {
        }
    }

    @Test
    @DisplayName("E01 重复注册同名 Bean 必须立即失败且不得覆盖原定义")
    void e01_duplicateRegistrationIsRejected() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("plain", PlainBean.class, ScopeType.SINGLETON);

            BeanDefinitionException ex = assertThrows(BeanDefinitionException.class,
                    () -> ctx.register("plain", TwoConstructorBean.class, ScopeType.PROTOTYPE));
            assertTrue(ex.getMessage().contains("plain"));
            assertEquals(PlainBean.class, ctx.getRegistry().getBeanDefinition("plain").beanClass(),
                    "重复注册失败后原定义必须保持不变");
        }
    }

    @Test
    @DisplayName("E02 查找缺失 Bean 与缺失依赖都必须明确报告，而不是静默 new 或注入 null")
    void e02_missingBeanAndMissingDependencyAreReported() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("needsMissing", NeedsMissingDependency.class, ScopeType.SINGLETON);
            ctx.start();

            assertThrows(NoSuchBeanDefinitionException.class, () -> ctx.getBean("absent"));
            assertThrows(NoSuchBeanDefinitionException.class,
                    () -> ctx.getBean(MissingDependencyPort.class));

            NoSuchBeanDefinitionException ex = assertThrows(NoSuchBeanDefinitionException.class,
                    () -> ctx.getBean(NeedsMissingDependency.class));
            assertNotNull(ex.getMessage());
            assertTrue(ex.getMessage().contains("MissingDependencyPort"),
                    "缺失依赖的错误信息应指出缺失的参数类型");
        }
    }

    @Test
    @DisplayName("E03 存在多个 public 构造器时明确失败")
    void e03_multiplePublicConstructorsAreRejected() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("twoCtors", TwoConstructorBean.class, ScopeType.SINGLETON);
            ctx.start();

            BeanCreationException ex = assertThrows(BeanCreationException.class,
                    () -> ctx.getBean("twoCtors"));
            assertTrue(ex.getMessage().contains("public constructors") || ex.getMessage().contains("构造器"),
                    "错误信息应说明构造器数量不满足“恰好一个”的要求");
        }
    }

    @Test
    @DisplayName("E04 关闭后获取 Bean 必须拒绝，启动后注册也必须拒绝")
    void e04_closedContextRejectsGetBeanAndRunningContextRejectsRegister() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.register("plain", PlainBean.class, ScopeType.SINGLETON);
        ctx.start();

        assertThrows(ContainerStateException.class,
                () -> ctx.register("late", PlainBean.class, ScopeType.SINGLETON),
                "start() 之后进入 RUNNING，不允许再注册");

        ctx.close();
        assertThrows(ContainerStateException.class, () -> ctx.getBean("plain"));
        assertThrows(ContainerStateException.class, () -> ctx.getBean(PlainBean.class));
    }

    @Test
    @DisplayName("E05 类标注 @Monitored 却未实现接口时必须报告 AOP 代理异常")
    void e05_monitoredClassWithoutInterfaceIsRejected() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("noInterface", MonitoredWithoutInterface.class, ScopeType.SINGLETON);
            ctx.start();

            assertThrows(AopProxyException.class, () -> ctx.getBean("noInterface"));
        }
    }
}
