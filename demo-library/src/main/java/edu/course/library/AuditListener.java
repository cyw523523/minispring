package edu.course.library;

import edu.course.library.event.BorrowEventListener;
import edu.course.library.event.BorrowSucceededEvent;
import edu.course.minispring.annotation.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 审计监听器（观察者模式观察者二）：只记录借阅成功事件，不做任何通知。
 *
 * <p>审计与通知同源订阅同一个事件，二者互不影响，也不被借阅主流程硬编码调用。
 */
@Component
public final class AuditListener implements BorrowEventListener {

    private final List<String> entries = new ArrayList<>();

    @Override
    public void onBorrowSucceeded(BorrowSucceededEvent event) {
        entries.add(event.borrowerId() + ":" + event.bookId() + ":" + event.borrowDays());
    }

    /**
     * 已记录的审计事件条数（B06 断言入口）。
     */
    public int getAuditCount() {
        return entries.size();
    }

    /**
     * 只读审计流水快照，格式为 {@code borrowerId:bookId:borrowDays}。
     */
    public List<String> getEntries() {
        return List.copyOf(entries);
    }
}
