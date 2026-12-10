package edu.course.minispring.core;

/**
 * 进阶选做：@Component 目录扫描器接口。
 * 扫描器只负责发现类并调用 BeanDefinitionRegistry 注册元信息，不得直接 new 对象、执行 @Init 或创建代理。
 */
public interface ComponentScanner {

    void scan(String basePackage, BeanDefinitionRegistry registry);
}
