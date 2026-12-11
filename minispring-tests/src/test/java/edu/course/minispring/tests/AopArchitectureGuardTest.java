package edu.course.minispring.tests;

import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.aop.InvocationRecorder;
import edu.course.minispring.aop.JdkProxyFactory;
import edu.course.minispring.aop.ProxyFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 成员 2 的架构门禁（任务书 §2 包所有权 + AGENTS.md 第 1 条红线）：
 * 守护 aop/ 与 metrics/ 两个自研包不越界依赖业务模块、不引入任何第三方 IoC/AOP/字节码增强库，
 * 并且代理实现只允许使用 JDK 动态代理。
 */
public class AopArchitectureGuardTest {

    private static final List<String> FORBIDDEN_IMPORT_PREFIXES = List.of(
            "edu.course.venue",
            "edu.course.library",
            "org.springframework",
            "com.google.inject",
            "org.aspectj",
            "net.sf.cglib",
            "org.javassist",
            "net.bytebuddy",
            "lombok"
    );

    private static Path moduleSourceOf(String packagePath) {
        return Path.of("..", "minispring-core", "src", "main", "java",
                "edu", "course", "minispring", packagePath);
    }

    @Test
    @DisplayName("AOP-GUARD-01: aop 包零业务依赖、零第三方容器/字节码增强库依赖")
    void aopPackageHasNoForbiddenDependencies() throws IOException {
        assertPackageFreeOfForbiddenImports("aop");
    }

    @Test
    @DisplayName("AOP-GUARD-02: metrics 包零业务依赖、零第三方容器/字节码增强库依赖")
    void metricsPackageHasNoForbiddenDependencies() throws IOException {
        assertPackageFreeOfForbiddenImports("metrics");
    }

    private static void assertPackageFreeOfForbiddenImports(String packagePath) throws IOException {
        Path packageDir = moduleSourceOf(packagePath);
        assertTrue(Files.isDirectory(packageDir), "Package directory must exist: " + packageDir.toAbsolutePath());

        try (Stream<Path> files = Files.walk(packageDir)) {
            List<Path> javaFiles = files.filter(p -> p.toString().endsWith(".java")).toList();
            assertFalse(javaFiles.isEmpty(), "Package [" + packagePath + "] must contain Java sources");

            for (Path file : javaFiles) {
                String content = Files.readString(file);
                for (String forbidden : FORBIDDEN_IMPORT_PREFIXES) {
                    assertFalse(
                            content.contains("import " + forbidden),
                            "Forbidden import [" + forbidden + "] found in " + file
                    );
                }
            }
        }
    }

    @Test
    @DisplayName("AOP-GUARD-03: 代理只能由 JDK 动态代理生成，不得出现 CGLIB 风格子类代理")
    void proxyIsGeneratedByJdkDynamicProxyOnly() {
        InvocationRecorder recorder = new InvocationRecorder();
        ProxyFactory factory = new JdkProxyFactory(recorder);
        Greeting greeting = (Greeting) factory.createProxy(new GreetingImpl(), GreetingImpl.class);

        assertTrue(Proxy.isProxyClass(greeting.getClass()), "Proxy.isProxyClass must be true");
        String proxyClassName = greeting.getClass().getName();
        assertFalse(proxyClassName.contains("$$"),
                "CGLIB 子类代理的类名通常包含 $$，实际为: " + proxyClassName);
        assertTrue(proxyClassName.startsWith("jdk.proxy") || proxyClassName.startsWith("com.sun.proxy"),
                "JDK 动态代理类名应位于 jdk.proxy/com.sun.proxy 包下，实际为: " + proxyClassName);
    }

    @Test
    @DisplayName("AOP-GUARD-04: @Monitored 必须保持 RUNTIME 保留策略（否则运行时无法判定增强）")
    void monitoredAnnotationKeepsRuntimeRetention() {
        Retention retention = Monitored.class.getAnnotation(Retention.class);
        assertNotNull(retention);
        assertEquals(RetentionPolicy.RUNTIME, retention.value());
    }

    public interface Greeting {
        String hello();
    }

    public static class GreetingImpl implements Greeting {
        @Monitored
        @Override
        public String hello() {
            return "hello";
        }
    }
}
