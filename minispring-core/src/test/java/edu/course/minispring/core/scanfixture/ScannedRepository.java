package edu.course.minispring.core.scanfixture;

import edu.course.minispring.annotation.Component;
import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;

import java.util.concurrent.atomic.AtomicInteger;

@Component
public class ScannedRepository {

    public static final AtomicInteger CONSTRUCT_COUNT = new AtomicInteger();
    public static final AtomicInteger INIT_COUNT = new AtomicInteger();
    public static final AtomicInteger DESTROY_COUNT = new AtomicInteger();

    public static void resetCounters() {
        CONSTRUCT_COUNT.set(0);
        INIT_COUNT.set(0);
        DESTROY_COUNT.set(0);
    }

    public ScannedRepository() {
        CONSTRUCT_COUNT.incrementAndGet();
    }

    @Init
    public void onInit() {
        INIT_COUNT.incrementAndGet();
    }

    @Destroy
    public void onDestroy() {
        DESTROY_COUNT.incrementAndGet();
    }

    public String loadValue() {
        return "from-scanned-repo";
    }
}
