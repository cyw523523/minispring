package edu.course.library.event;
import edu.course.library.ReaderType;

public record BorrowSucceededEvent(String borrowerId, ReaderType readerType, String bookId, int borrowDays) {

    public String noticeText() {
        return "图书已借出:" + bookId + ":" + borrowDays;
    }
}
