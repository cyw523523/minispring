package edu.course.minispring.aop;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 内存轨迹记录器：供日志拦截器、耗时拦截器与代理调用链写入事件，供 JUnit 5 测试精确断言。
 */
public class InvocationRecorder {

    private final List<InvocationEvent> events = new ArrayList<>();

    public void record(InvocationEvent event) {
        if (event != null) {
            events.add(event);
        }
    }

    public List<InvocationEvent> getEvents() {
        return Collections.unmodifiableList(new ArrayList<>(events));
    }

    public List<InvocationPhase> getPhases() {
        return events.stream().map(InvocationEvent::phase).toList();
    }

    public void clear() {
        events.clear();
    }
}
