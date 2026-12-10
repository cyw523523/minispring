package edu.course.minispring.tests;

import edu.course.library.notice.LegacySmsClient;
import edu.course.minispring.annotation.Component;
import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.annotation.Qualifier;
import edu.course.minispring.core.BeanAccessStats;
import edu.course.minispring.core.BeanDefinition;
import edu.course.minispring.core.ContextState;
import edu.course.minispring.core.DefaultBeanDefinitionRegistry;
import edu.course.minispring.core.MiniApplicationContext;
import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.exception.BeanDefinitionException;
import edu.course.minispring.core.exception.ContainerStateException;
import edu.course.minispring.core.exception.NoSuchBeanDefinitionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 基底契约与架构红线守护测试（随后续开发持续保留，每次 mvn clean verify 自动把关）。
 * 成员 5 将在此模块下继续补充完整 T01–T18 验收测试及补充异常测试。
 */
class BaselineArchitectureAndContractTest {

    static class DummyBean {
    }

    @Test
    @DisplayName("ARCH-01: minispring-core 源码必须与业务模块和第三方容器 100% 解耦")
    void coreModuleMustNotImportDemoOrForbiddenFrameworks() throws IOException {
        Path coreSrc = Path.of("..", "minispring-core", "src", "main", "java");
        assertTrue(Files.isDirectory(coreSrc), "minispring-core source directory must exist: " + coreSrc.toAbsolutePath());

        List<String> forbiddenPrefixes = List.of(
                "edu.course.venue",
                "edu.course.library",
                "org.springframework",
                "com.google.inject",
                "net.sf.cglib"
        );

        try (Stream<Path> files = Files.walk(coreSrc)) {
            List<Path> javaFiles = files.filter(p -> p.toString().endsWith(".java")).toList();
            assertFalse(javaFiles.isEmpty(), "minispring-core must contain Java source files");

            for (Path file : javaFiles) {
                String content = Files.readString(file);
                for (String forbidden : forbiddenPrefixes) {
                    assertFalse(
                            content.contains("import " + forbidden),
                            "Forbidden import [" + forbidden + "] found in " + file
                    );
                }
            }
        }
    }

    @Test
    @DisplayName("ARCH-02: 4 个必做注解与 @Component 具备 RUNTIME 保留策略和正确 @Target")
    void customAnnotationsHaveCorrectMetaAnnotations() {
        assertAnnotationMeta(Qualifier.class, ElementType.PARAMETER);
        assertAnnotationMeta(Init.class, ElementType.METHOD);
        assertAnnotationMeta(Destroy.class, ElementType.METHOD);
        assertAnnotationMeta(Monitored.class, ElementType.METHOD);
        assertAnnotationMeta(Component.class, ElementType.TYPE);
    }

    @Test
    @DisplayName("ARCH-03: LegacySmsClient 类声明与 pushText 签名严格符合任务书不可修改约定")
    void legacySmsClientSignatureRemainsIntact() throws NoSuchMethodException {
        assertTrue(Modifier.isFinal(LegacySmsClient.class.getModifiers()), "LegacySmsClient must remain final");
        assertEquals(1, LegacySmsClient.class.getConstructors().length,
                "LegacySmsClient must keep exactly one public constructor for container compatibility");

        Method pushText = LegacySmsClient.class.getMethod("pushText", String.class, String.class);
        assertEquals(boolean.class, pushText.getReturnType());

        LegacySmsClient ok = new LegacySmsClient();
        assertTrue(ok.pushText("13800000000", "hello"));
        assertEquals(1, ok.getPushCount());

        LegacySmsClient fail = LegacySmsClient.failingClient();
        assertFalse(fail.pushText("13800000000", "hello"));
        assertEquals(1, fail.getPushCount());
    }

    @Test
    @DisplayName("BASE-01: DefaultBeanDefinitionRegistry 支持唯一注册、禁止重名覆盖与按类型检索")
    void registryEnforcesUniqueNameAndTypeLookup() {
        DefaultBeanDefinitionRegistry registry = new DefaultBeanDefinitionRegistry();
        registry.registerBeanDefinition(new BeanDefinition("dummy", DummyBean.class, ScopeType.SINGLETON));

        assertTrue(registry.containsBeanDefinition("dummy"));
        assertEquals(List.of("dummy"), registry.getBeanNamesForType(DummyBean.class));
        assertEquals(List.of("dummy"), registry.getBeanNamesForType(Object.class));

        assertThrows(BeanDefinitionException.class, () ->
                registry.registerBeanDefinition(new BeanDefinition("dummy", DummyBean.class, ScopeType.PROTOTYPE)));

        assertThrows(NoSuchBeanDefinitionException.class, () -> registry.getBeanDefinition("missing"));
    }

    @Test
    @DisplayName("BASE-02: MiniApplicationContext 状态机约束与幂等 close 正确生效")
    void contextStateMachineAndIdempotentClose() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        assertEquals(ContextState.NEW, ctx.getState());
        assertEquals(BeanAccessStats.empty(), ctx.getBeanAccessStats());

        ctx.register("dummy", DummyBean.class, ScopeType.SINGLETON);
        assertThrows(ContainerStateException.class, () -> ctx.getBean("dummy"));

        ctx.start();
        assertEquals(ContextState.RUNNING, ctx.getState());
        assertThrows(ContainerStateException.class, () ->
                ctx.register("another", DummyBean.class, ScopeType.SINGLETON));

        ctx.close();
        assertEquals(ContextState.CLOSED, ctx.getState());
        assertDoesNotThrow(ctx::close, "close() must be idempotent");
        assertThrows(ContainerStateException.class, () -> ctx.getBean("dummy"));
        assertThrows(ContainerStateException.class, () -> ctx.getBean(DummyBean.class));
    }

    private static void assertAnnotationMeta(Class<?> annotationClass, ElementType expectedTarget) {
        Retention retention = annotationClass.getAnnotation(Retention.class);
        assertNotNull(retention, annotationClass.getSimpleName() + " must have @Retention");
        assertEquals(RetentionPolicy.RUNTIME, retention.value());

        Target target = annotationClass.getAnnotation(Target.class);
        assertNotNull(target, annotationClass.getSimpleName() + " must have @Target");
        assertArrayEquals(new ElementType[]{expectedTarget}, target.value());
    }
}
