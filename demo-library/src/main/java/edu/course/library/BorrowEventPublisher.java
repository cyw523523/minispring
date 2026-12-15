package edu.course.library;

import edu.course.library.event.BorrowEventListener;
import edu.course.library.event.BorrowSucceededEvent;
import edu.course.minispring.annotation.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 借阅成功事件发布器（观察者模式主题）。
 *
 * <p>监听器由装配方显式登记（容器不支持集合注入），发布时同步按登记顺序逐个投递一次；
 * 监听器抛出的异常原样向上传播，不吞异常、不做补偿。
 */
@Component
public final class BorrowEventPublisher {

    private final List<BorrowEventListener> listeners = new ArrayList<>();

    /**
     * 登记一个监听器；同一实例重复登记会被忽略，保证每个监听器对同一事件只收到一次。
     */
    public void addListener(BorrowEventListener listener) {
        if (listener == null) {
            throw new IllegalArgumentException("INVALID_ARGUMENT:listener");
        }
        for (BorrowEventListener existing : listeners) {
            if (existing == listener) {
                return;
            }
        }
        listeners.add(listener);
    }

    /**
     * 同步向所有已登记监听器派发一次事件。
     */
    public void publish(BorrowSucceededEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("INVALID_ARGUMENT:event");
        }
        for (BorrowEventListener listener : listeners) {
            listener.onBorrowSucceeded(event);
        }
    }

    public int listenerCount() {
        return listeners.size();
    }
}
