package edu.course.minispring.core.exception;

/**
 * 在不合法的容器生命周期状态下调用操作时抛出（例如 RUNNING/CLOSED 时注册，NEW/CLOSED 时 getBean）。
 */
public class ContainerStateException extends MiniSpringException {
    public ContainerStateException(String message) {
        super(message);
    }
}
