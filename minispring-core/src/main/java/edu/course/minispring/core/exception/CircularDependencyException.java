package edu.course.minispring.core.exception;

import java.util.List;

/**
 * 检测到构造器循环依赖时抛出，并在异常信息中展示完整依赖环路径（如 a -> b -> a）。
 */
public class CircularDependencyException extends BeanCreationException {
    private final List<String> dependencyPath;

    public CircularDependencyException(List<String> dependencyPath) {
        super("Circular dependency detected: " + String.join(" -> ", dependencyPath));
        this.dependencyPath = List.copyOf(dependencyPath);
    }

    public List<String> getDependencyPath() {
        return dependencyPath;
    }
}
