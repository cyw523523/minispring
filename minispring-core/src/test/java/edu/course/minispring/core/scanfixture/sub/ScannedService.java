package edu.course.minispring.core.scanfixture.sub;

import edu.course.minispring.annotation.Component;
import edu.course.minispring.core.scanfixture.ScannedRepository;

@Component
public class ScannedService {

    private final ScannedRepository repository;

    public ScannedService(ScannedRepository repository) {
        this.repository = repository;
    }

    public ScannedRepository getRepository() {
        return repository;
    }

    public String greet() {
        return "service:" + repository.loadValue();
    }
}
