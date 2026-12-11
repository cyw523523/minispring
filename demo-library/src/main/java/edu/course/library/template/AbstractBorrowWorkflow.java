package edu.course.library.template;

import edu.course.library.Book;
import edu.course.library.BookCatalog;
import edu.course.library.BookNotFoundException;
import edu.course.library.BorrowEventPublisher;
import edu.course.library.BorrowPolicyRouter;
import edu.course.library.BorrowRecord;
import edu.course.library.BorrowRecordStore;
import edu.course.library.BorrowRejectedException;
import edu.course.library.ReaderType;
import edu.course.library.event.BorrowSucceededEvent;
import edu.course.library.strategy.BorrowPolicy;

import java.util.Objects;

/**
 * 借阅流程模板（模板方法模式）：{@link #execute} 固定
 * “校验 → 取书 → 解析策略 → 迁移并记账 → 扩展钩子 → 发布事件”的骨架与顺序，
 * 子类只能覆写 {@link #afterBorrowCommitted} 扩展点。
 *
 * <p>顺序保证 B06：事件发布位于提交成功之后，任何拒绝路径都会在发布前抛出，因此失败绝不发布事件。
 */
public abstract class AbstractBorrowWorkflow {

    private final BookCatalog bookCatalog;
    private final BorrowPolicyRouter policyRouter;
    private final BorrowEventPublisher eventPublisher;
    private final BorrowRecordStore recordStore;

    protected AbstractBorrowWorkflow(
            BookCatalog bookCatalog,
            BorrowPolicyRouter policyRouter,
            BorrowEventPublisher eventPublisher,
            BorrowRecordStore recordStore
    ) {
        this.bookCatalog = Objects.requireNonNull(bookCatalog, "bookCatalog must not be null");
        this.policyRouter = Objects.requireNonNull(policyRouter, "policyRouter must not be null");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "eventPublisher must not be null");
        this.recordStore = Objects.requireNonNull(recordStore, "recordStore must not be null");
    }

    /**
     * 执行一次借阅，返回本次借期天数；状态非法时抛出业务异常且零副作用。
     */
    public final int execute(String borrowerId, ReaderType readerType, String bookId) {
        requireNotBlank("borrowerId", borrowerId);
        requireNotBlank("bookId", bookId);

        Book book = locate(bookId);
        BorrowPolicy policy = policyRouter.policyFor(readerType);
        int borrowDays = policy.borrowDays();

        book.borrow();
        recordStore.append(new BorrowRecord(borrowerId, readerType, bookId, borrowDays));

        BorrowSucceededEvent event = new BorrowSucceededEvent(borrowerId, readerType, bookId, borrowDays);
        afterBorrowCommitted(event);
        eventPublisher.publish(event);
        return borrowDays;
    }

    /**
     * 扩展点：借阅提交成功、事件发布之前的附加处理。默认空实现。
     */
    protected void afterBorrowCommitted(BorrowSucceededEvent event) {
    }

    private Book locate(String bookId) {
        Book book = bookCatalog.find(bookId);
        if (book == null) {
            throw new BookNotFoundException("BOOK_NOT_FOUND:" + bookId);
        }
        return book;
    }

    private static void requireNotBlank(String argumentName, String value) {
        if (value == null || value.isBlank()) {
            throw new BorrowRejectedException("INVALID_ARGUMENT:" + argumentName);
        }
    }
}
