package edu.course.minispring.core.scanfixture;

import edu.course.minispring.annotation.Component;

/**
 * 抽象类即便标注 @Component 也不应作为具体 Bean 注册。
 */
@Component
public abstract class IgnoredAbstractComponent {
}
