package edu.course.minispring.core;

import edu.course.minispring.annotation.Qualifier;
import edu.course.minispring.core.exception.BeanCreationException;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.util.Objects;

/**
 * 通用反射对象创建器（框架工厂思想）：
 * 仅依赖 Java 反射与注册元信息在运行时实例化事先未知的业务类，绝不硬编码任何业务类型。
 *
 * <p>严格遵守任务书第 4.2 节：
 * 1. Bean 必须是具体可实例化类（非接口、抽象类、枚举、注解、数组或原始类型）；
 * 2. 必须恰好声明一个 public 构造器（可为无参）；
 * 3. 逐个解析构造器参数（不支持原始类型/值类型，缺失依赖绝不注入 null）；
 * 4. 参数标注 @Qualifier 时按精确名称限定，否则按类型唯一匹配。
 */
public class ReflectiveBeanCreator implements BeanCreator {

    private final DependencyResolver dependencyResolver;

    public ReflectiveBeanCreator(DependencyResolver dependencyResolver) {
        this.dependencyResolver = Objects.requireNonNull(dependencyResolver, "dependencyResolver must not be null");
    }

    @Override
    public Object createInstance(BeanDefinition definition) {
        Objects.requireNonNull(definition, "definition must not be null");
        Class<?> beanClass = definition.beanClass();
        String beanName = definition.name();

        validateConcreteClass(beanName, beanClass);
        Constructor<?> constructor = resolveSinglePublicConstructor(beanName, beanClass);

        Parameter[] parameters = constructor.getParameters();
        Object[] args = new Object[parameters.length];
        for (int i = 0; i < parameters.length; i++) {
            Parameter parameter = parameters[i];
            Class<?> paramType = parameter.getType();
            if (paramType.isPrimitive() || paramType == String.class) {
                throw new BeanCreationException(
                        "Unsupported primitive/value type dependency [" + paramType.getName()
                                + "] at parameter index " + i + " for bean [" + beanName + "]");
            }
            Qualifier qualifier = parameter.getAnnotation(Qualifier.class);
            String qualifierName = (qualifier != null) ? qualifier.value() : null;
            if (qualifier != null && qualifierName.isBlank()) {
                throw new BeanCreationException(
                        "@Qualifier value must not be blank at parameter index " + i + " for bean [" + beanName + "]");
            }
            args[i] = dependencyResolver.resolveDependency(paramType, qualifierName, beanName);
        }

        try {
            return constructor.newInstance(args);
        } catch (InvocationTargetException e) {
            Throwable targetException = e.getTargetException();
            throw new BeanCreationException(
                    "Constructor of bean [" + beanName + "] (" + beanClass.getName()
                            + ") threw an exception: " + targetException.getMessage(),
                    targetException);
        } catch (ReflectiveOperationException e) {
            throw new BeanCreationException(
                    "Failed to instantiate bean [" + beanName + "] of class [" + beanClass.getName() + "]",
                    e);
        }
    }

    private void validateConcreteClass(String beanName, Class<?> beanClass) {
        if (beanClass.isInterface()
                || Modifier.isAbstract(beanClass.getModifiers())
                || beanClass.isEnum()
                || beanClass.isAnnotation()
                || beanClass.isArray()
                || beanClass.isPrimitive()) {
            throw new BeanCreationException(
                    "Bean [" + beanName + "] class [" + beanClass.getName() + "] must be a concrete instantiable class");
        }
    }

    private Constructor<?> resolveSinglePublicConstructor(String beanName, Class<?> beanClass) {
        Constructor<?>[] publicConstructors = beanClass.getConstructors();
        if (publicConstructors.length == 0) {
            throw new BeanCreationException(
                    "Bean [" + beanName + "] class [" + beanClass.getName()
                            + "] has no public constructor (must have exactly one)");
        }
        if (publicConstructors.length > 1) {
            throw new BeanCreationException(
                    "Bean [" + beanName + "] class [" + beanClass.getName()
                            + "] has " + publicConstructors.length
                            + " public constructors (must have exactly one)");
        }
        return publicConstructors[0];
    }
}
