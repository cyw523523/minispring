package edu.course.minispring.core;

import edu.course.minispring.annotation.Component;
import edu.course.minispring.core.exception.BeanDefinitionException;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * 进阶选做：限定范围的 @Component 目录扫描器。
 *
 * <p>职责严格边界（任务书第 3.2 节）：
 * 1. 仅扫描普通编译输出目录（file: 协议）中的 .class 文件，递归子包；不扫描 JAR 或模块路径；
 * 2. 仅识别类上直接标注的 @Component 且为具体可实例化类；
 * 3. Bean 名称按类简单名首字母小写生成（如 VenueStore -> venueStore），默认 SINGLETON；
 * 4. 统一调用 BeanDefinitionRegistry.registerBeanDefinition() 注册元信息，重名按统一规则报错；
 * 5. 绝不直接创建对象、执行 @Init 或生成代理。
 */
public class DirectoryComponentScanner implements ComponentScanner {

    @Override
    public void scan(String basePackage, BeanDefinitionRegistry registry) {
        Objects.requireNonNull(registry, "registry must not be null");
        if (basePackage == null || basePackage.isBlank()) {
            throw new BeanDefinitionException("basePackage must not be null or blank");
        }

        ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
        if (classLoader == null) {
            classLoader = DirectoryComponentScanner.class.getClassLoader();
        }

        String packagePath = basePackage.replace('.', '/');
        Set<String> discoveredClassNames = new LinkedHashSet<>();

        try {
            Enumeration<URL> resources = classLoader.getResources(packagePath);
            while (resources.hasMoreElements()) {
                URL resource = resources.nextElement();
                if (!"file".equalsIgnoreCase(resource.getProtocol())) {
                    continue;
                }
                Path rootDir = Path.of(resource.toURI());
                if (!Files.isDirectory(rootDir)) {
                    continue;
                }
                collectClassNames(basePackage, rootDir, discoveredClassNames);
            }
        } catch (IOException | URISyntaxException e) {
            throw new BeanDefinitionException("Failed to scan package [" + basePackage + "]: " + e.getMessage(), e);
        }

        for (String className : discoveredClassNames) {
            Class<?> candidate = loadClassWithoutInit(className, classLoader);
            if (!candidate.isAnnotationPresent(Component.class)) {
                continue;
            }
            if (!isConcreteInstantiableClass(candidate)) {
                continue;
            }
            String beanName = defaultBeanName(candidate);
            registry.registerBeanDefinition(new BeanDefinition(beanName, candidate, ScopeType.SINGLETON));
        }
    }

    private void collectClassNames(String basePackage, Path rootDir, Set<String> outClassNames) throws IOException {
        List<Path> classFiles = new ArrayList<>();
        try (Stream<Path> stream = Files.walk(rootDir)) {
            stream.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".class"))
                    .forEach(classFiles::add);
        }
        classFiles.sort(Comparator.comparing(Path::toString));

        for (Path classFile : classFiles) {
            Path relative = rootDir.relativize(classFile);
            String relativeStr = relative.toString();
            String withoutExt = relativeStr.substring(0, relativeStr.length() - ".class".length());
            String dotted = withoutExt.replace('\\', '.').replace('/', '.');
            outClassNames.add(basePackage + "." + dotted);
        }
    }

    private Class<?> loadClassWithoutInit(String className, ClassLoader classLoader) {
        try {
            return Class.forName(className, false, classLoader);
        } catch (ClassNotFoundException | LinkageError e) {
            throw new BeanDefinitionException("Failed to load scanned class [" + className + "]", e);
        }
    }

    private boolean isConcreteInstantiableClass(Class<?> candidate) {
        if (candidate.isInterface()
                || Modifier.isAbstract(candidate.getModifiers())
                || candidate.isEnum()
                || candidate.isAnnotation()
                || candidate.isAnonymousClass()
                || candidate.isLocalClass()) {
            return false;
        }
        if (candidate.getEnclosingClass() != null && !Modifier.isStatic(candidate.getModifiers())) {
            return false;
        }
        return true;
    }

    static String defaultBeanName(Class<?> clazz) {
        String simpleName = clazz.getSimpleName();
        if (simpleName.isEmpty()) {
            throw new BeanDefinitionException("Cannot derive bean name for anonymous class: " + clazz.getName());
        }
        if (simpleName.length() == 1) {
            return simpleName.toLowerCase();
        }
        return Character.toLowerCase(simpleName.charAt(0)) + simpleName.substring(1);
    }
}
