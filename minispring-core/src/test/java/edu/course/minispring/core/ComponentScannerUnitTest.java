package edu.course.minispring.core;

import edu.course.minispring.core.exception.BeanDefinitionException;
import edu.course.minispring.core.exception.ContainerStateException;
import edu.course.minispring.core.scanfixture.IgnoredAbstractComponent;
import edu.course.minispring.core.scanfixture.IgnoredPlainClass;
import edu.course.minispring.core.scanfixture.ScannedRepository;
import edu.course.minispring.core.scanfixture.sub.ScannedService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 进阶选做：@Component 目录自动扫描单元测试（验证与显式注册共享同一 BeanDefinitionRegistry 与生命周期流程）。
 */
class ComponentScannerUnitTest {

    @BeforeEach
    void reset() {
        ScannedRepository.resetCounters();
    }

    @Test
    @DisplayName("SCAN-01: 递归扫描 @Component 并统一注册为 SINGLETON，扫描阶段不提前实例化，DI 与生命周期与显式注册一致")
    void scanRegistersDefinitionsLazilyAndReusesCoreLifecycle() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.scan("edu.course.minispring.core.scanfixture");

        assertTrue(ctx.getRegistry().containsBeanDefinition("scannedRepository"));
        assertTrue(ctx.getRegistry().containsBeanDefinition("scannedService"));
        assertFalse(ctx.getRegistry().containsBeanDefinition("ignoredPlainClass"));
        assertFalse(ctx.getRegistry().containsBeanDefinition("ignoredAbstractComponent"));
        assertTrue(ctx.getRegistry().getBeanNamesForType(IgnoredPlainClass.class).isEmpty());
        assertTrue(ctx.getRegistry().getBeanNamesForType(IgnoredAbstractComponent.class).isEmpty());

        // 扫描器绝不得提前 new 对象或触发 @Init
        assertEquals(0, ScannedRepository.CONSTRUCT_COUNT.get());
        assertEquals(0, ScannedRepository.INIT_COUNT.get());

        ctx.start();
        assertEquals(0, ScannedRepository.CONSTRUCT_COUNT.get());

        ScannedService service = ctx.getBean(ScannedService.class);
        ScannedRepository repo = (ScannedRepository) ctx.getBean("scannedRepository");
        assertSame(repo, service.getRepository());
        assertEquals("service:from-scanned-repo", service.greet());
        assertEquals(1, ScannedRepository.CONSTRUCT_COUNT.get());
        assertEquals(1, ScannedRepository.INIT_COUNT.get());

        ctx.close();
        assertEquals(1, ScannedRepository.DESTROY_COUNT.get());
    }

    @Test
    @DisplayName("SCAN-02: 扫描与显式注册重名必须明确报错（统一走 BeanDefinitionRegistry 防覆盖规则）")
    void scanDuplicateNameWithExplicitRegisterThrowsBeanDefinitionException() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("scannedRepository", ScannedRepository.class, ScopeType.SINGLETON);
            assertThrows(BeanDefinitionException.class, () ->
                    ctx.scan("edu.course.minispring.core.scanfixture"));
        }
    }

    @Test
    @DisplayName("SCAN-03: scan 仅允许在 NEW 状态调用，RUNNING/CLOSED 状态调用必须拒绝")
    void scanOnlyAllowedInNewState() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.start();
        assertThrows(ContainerStateException.class, () ->
                ctx.scan("edu.course.minispring.core.scanfixture"));
        ctx.close();
        assertThrows(ContainerStateException.class, () ->
                ctx.scan("edu.course.minispring.core.scanfixture"));
    }
}
