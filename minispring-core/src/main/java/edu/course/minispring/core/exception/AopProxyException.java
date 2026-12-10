package edu.course.minispring.core.exception;

/**
 * JDK 动态代理创建或方法拦截配置非法时抛出（例如类标注了 @Monitored 却未实现任何业务接口）。
 */
public class AopProxyException extends MiniSpringException {
    public AopProxyException(String message) {
        super(message);
    }

    public AopProxyException(String message, Throwable cause) {
        super(message, cause);
    }
}
