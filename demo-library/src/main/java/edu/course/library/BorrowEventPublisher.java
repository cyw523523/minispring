package edu.course.library;

import java.util.ArrayList;
import java.util.List;

import edu.course.library.event.BorrowEventListener;
import edu.course.library.event.BorrowSucceededEvent;
import edu.course.minispring.annotation.Component;

/**
 * 借阅成功事件发布器
 */
@Component
public final class BorrowEventPublisher {
    // 保存了所有订阅了借阅成功事件的监听器
    private final List<BorrowEventListener> listeners = new ArrayList<>();
    //注册监听器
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

    // 发布借阅成功事件，挨个通知监听器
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
