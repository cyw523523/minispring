package edu.course.library;

import java.util.ArrayList;
import java.util.List;

import edu.course.library.event.BorrowEventListener;
import edu.course.library.event.BorrowSucceededEvent;
import edu.course.minispring.annotation.Component;

/**
 * 审计监听器（观察者模式观察者二）：只记录借阅成功事件，不做任何通知。
 */
@Component
public final class AuditListener implements BorrowEventListener {

    private final List<String> entries = new ArrayList<>();

    @Override
    public void onBorrowSucceeded(BorrowSucceededEvent event) {
        entries.add(event.borrowerId() + ":" + event.bookId() + ":" + event.borrowDays());
    }

    public int getAuditCount() {
        return entries.size();
    }

    public List<String> getEntries() {
        return List.copyOf(entries);
    }
}
