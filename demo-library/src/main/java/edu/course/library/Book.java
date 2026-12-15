package edu.course.library;

import edu.course.library.state.AvailableState;
import edu.course.library.state.BookState;
import edu.course.library.state.BorrowedState;
import edu.course.library.state.MaintenanceState;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * 图书（状态模式上下文，领域对象，不作为容器 Bean 管理）。
 *
 * <p>不含任何状态分支：{@link #borrow()} 与 {@link #returnBook()} 只把动作委托给当前
 * {@link BookState}，由状态对象决定允许与否以及后继状态；上下文仅负责保存状态。
 */
public final class Book {

    private static final Map<BookStatus, BookState> INITIAL_STATES = initialStates();

    private final String bookId;
    private final String title;
    private BookState state;

    /**
     * 按初始状态创建一本图书；{@link BookStatus} 只用于挑选初始状态对象，不参与后续行为判定。
     */
    public Book(String bookId, String title, BookStatus initialStatus) {
        if (bookId == null || bookId.isBlank()) {
            throw new IllegalArgumentException("INVALID_ARGUMENT:bookId");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("INVALID_ARGUMENT:title");
        }
        if (initialStatus == null) {
            throw new IllegalArgumentException("INVALID_ARGUMENT:initialStatus");
        }
        this.bookId = bookId;
        this.title = title;
        this.state = Objects.requireNonNull(INITIAL_STATES.get(initialStatus), "unsupported status: " + initialStatus);
    }

    private static Map<BookStatus, BookState> initialStates() {
        EnumMap<BookStatus, BookState> map = new EnumMap<>(BookStatus.class);
        map.put(BookStatus.AVAILABLE, AvailableState.instance());
        map.put(BookStatus.BORROWED, BorrowedState.instance());
        map.put(BookStatus.MAINTENANCE, MaintenanceState.instance());
        return map;
    }

    public String bookId() {
        return bookId;
    }

    public String title() {
        return title;
    }

    public BookStatus status() {
        return state.status();
    }

    /**
     * 借出：委托当前状态判定，成功后切换为状态对象给出的后继状态；
     * 非法状态由状态对象抛出业务异常，本对象保持原状。
     */
    public void borrow() {
        transitionTo(state.onBorrow());
    }

    /**
     * 归还：委托当前状态判定，成功后切换为状态对象给出的后继状态；
     * 非法状态由状态对象抛出业务异常，本对象保持原状。
     */
    public void returnBook() {
        transitionTo(state.onReturn());
    }

    private void transitionTo(BookState next) {
        if (next == null) {
            throw new IllegalArgumentException("STATE_REQUIRED");
        }
        this.state = next;
    }
}
