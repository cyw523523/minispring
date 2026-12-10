package edu.course.minispring.core.exception;

import java.util.List;

/**
 * 按类型查找 Bean 时存在多个候选且未使用 @Qualifier 精确限定时抛出。
 */
public class NoUniqueBeanDefinitionException extends MiniSpringException {
    private final Class<?> requiredType;
    private final List<String> candidateNames;

    public NoUniqueBeanDefinitionException(Class<?> requiredType, List<String> candidateNames) {
        super("Expected single matching bean for type [" + requiredType.getName()
                + "] but found " + candidateNames.size() + ": " + candidateNames);
        this.requiredType = requiredType;
        this.candidateNames = List.copyOf(candidateNames);
    }

    public Class<?> getRequiredType() {
        return requiredType;
    }

    public List<String> getCandidateNames() {
        return candidateNames;
    }
}
