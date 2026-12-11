package edu.course.library;

import edu.course.library.event.BorrowSucceededEvent;
import edu.course.library.template.AbstractBorrowWorkflow;
import edu.course.minispring.annotation.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 标准借阅流程（模板方法模式的真实具体子类）：覆写 {@link #afterBorrowCommitted}
 * 记录“已提交借阅”台账。
 *
 * <p>该台账只用于证明扩展点在事件发布之前被调用；对外的通知与审计由观察者链路上的监听器完成，
 * 二者职责不重叠。
 */
@Component
public final class StandardBorrowWorkflow extends AbstractBorrowWorkflow {

    private final List<BorrowSucceededEvent> committedEvents = new ArrayList<>();

    public StandardBorrowWorkflow(
            BookCatalog bookCatalog,
            BorrowPolicyRouter policyRouter,
            BorrowEventPublisher eventPublisher,
            BorrowRecordStore recordStore
    ) {
        super(bookCatalog, policyRouter, eventPublisher, recordStore);
    }

    @Override
    protected void afterBorrowCommitted(BorrowSucceededEvent event) {
        committedEvents.add(event);
    }

    public int committedCount() {
        return committedEvents.size();
    }

    public List<BorrowSucceededEvent> getCommittedEvents() {
        return List.copyOf(committedEvents);
    }
}
