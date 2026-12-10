package edu.course.minispring.core;

import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.exception.MiniSpringException;

import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 生命周期回调管理器：负责校验并触发原始目标对象上的 @Init 与 @Destroy 方法。
 * 规则：必须是 public、无参、void 返回值的实例方法。
 */
final class LifecycleManager {

    void validateLifecycleMethods(String beanName, Class<?> beanClass) {
        findAnnotatedMethods(beanName, beanClass, Init.class);
        findAnnotatedMethods(beanName, beanClass, Destroy.class);
    }

    void invokeInitMethods(String beanName, Object rawTarget) {
        List<Method> initMethods = findAnnotatedMethods(beanName, rawTarget.getClass(), Init.class);
        for (Method method : initMethods) {
            try {
                method.invoke(rawTarget);
            } catch (InvocationTargetException e) {
                Throwable cause = e.getTargetException();
                throw new BeanCreationException(
                        "@Init method [" + method.getName() + "] on bean [" + beanName + "] failed: " + cause.getMessage(),
                        cause);
            } catch (ReflectiveOperationException e) {
                throw new BeanCreationException(
                        "Failed to invoke @Init method [" + method.getName() + "] on bean [" + beanName + "]",
                        e);
            }
        }
    }

    void invokeDestroyMethods(String beanName, Object rawTarget) {
        List<Method> destroyMethods = findAnnotatedMethods(beanName, rawTarget.getClass(), Destroy.class);
        for (Method method : destroyMethods) {
            try {
                method.invoke(rawTarget);
            } catch (InvocationTargetException e) {
                Throwable cause = e.getTargetException();
                throw new MiniSpringException(
                        "@Destroy method [" + method.getName() + "] on bean [" + beanName + "] failed: " + cause.getMessage(),
                        cause);
            } catch (ReflectiveOperationException e) {
                throw new MiniSpringException(
                        "Failed to invoke @Destroy method [" + method.getName() + "] on bean [" + beanName + "]",
                        e);
            }
        }
    }

    private List<Method> findAnnotatedMethods(String beanName, Class<?> beanClass, Class<? extends Annotation> annotationType) {
        Map<String, Method> methodsByName = new LinkedHashMap<>();
        Class<?> current = beanClass;
        while (current != null && current != Object.class) {
            Method[] declared = current.getDeclaredMethods();
            List<Method> sorted = new ArrayList<>(List.of(declared));
            sorted.sort(Comparator.comparing(Method::getName));
            for (Method method : sorted) {
                if (method.isAnnotationPresent(annotationType)) {
                    validateSignature(beanName, beanClass, method, annotationType);
                    methodsByName.putIfAbsent(method.getName(), method);
                }
            }
            current = current.getSuperclass();
        }
        return List.copyOf(methodsByName.values());
    }

    private void validateSignature(
            String beanName,
            Class<?> beanClass,
            Method method,
            Class<? extends Annotation> annotationType
    ) {
        String annotationName = "@" + annotationType.getSimpleName();
        if (!Modifier.isPublic(method.getModifiers())
                || Modifier.isStatic(method.getModifiers())
                || method.getParameterCount() != 0
                || method.getReturnType() != void.class) {
            throw new BeanCreationException(
                    annotationName + " method [" + method.getName() + "] on bean [" + beanName
                            + "] (" + beanClass.getName() + ") must be a public non-static no-arg void method");
        }
    }
}
