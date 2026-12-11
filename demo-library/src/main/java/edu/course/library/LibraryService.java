package edu.course.library;

import edu.course.library.template.AbstractBorrowWorkflow;
import edu.course.minispring.annotation.Component;
import edu.course.minispring.annotation.Monitored;

/**
 * 图书借阅业务入口（B07：实现冻结接口 {@link LibraryOperations}，借阅相关方法由 MiniSpring 代理增强）。
 *
 * <p>本类只做门面委派：借阅编排在 {@link AbstractBorrowWorkflow}，期限规则在 {@link BorrowPolicy}，
 * 状态迁移在 {@link BookState}，通知与审计在观察者链路上。
 */
@Component
public final class LibraryService implements LibraryOperations {

    private final BookCatalog bookCatalog;
    private final AbstractBorrowWorkflow borrowWorkflow;
    private final BorrowRecordStore recordStore;

    public LibraryService(
            BookCatalog bookCatalog,
            AbstractBorrowWorkflow borrowWorkflow,
            BorrowRecordStore recordStore
    ) {
        this.bookCatalog = bookCatalog;
        this.borrowWorkflow = borrowWorkflow;
        this.recordStore = recordStore;
    }

    @Override
    @Monitored
    public int borrowBook(String borrowerId, ReaderType readerType, String bookId) {
        return borrowWorkflow.execute(borrowerId, readerType, bookId);
    }

    @Override
    @Monitored
    public void returnBook(String bookId) {
        if (bookId == null || bookId.isBlank()) {
            throw new BorrowRejectedException("INVALID_ARGUMENT:bookId");
        }
        Book book = bookCatalog.find(bookId);
        if (book == null) {
            throw new BookNotFoundException("BOOK_NOT_FOUND:" + bookId);
        }
        book.returnBook();
    }

    @Override
    public BookStatus getBookStatus(String bookId) {
        Book book = (bookId == null) ? null : bookCatalog.find(bookId);
        if (book == null) {
            throw new BookNotFoundException("BOOK_NOT_FOUND:" + bookId);
        }
        return book.status();
    }

    @Override
    public int getBorrowRecordCount() {
        return recordStore.count();
    }
}
