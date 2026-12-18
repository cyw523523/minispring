package edu.course.library;

public record BorrowRecord(String borrowerId, ReaderType readerType, String bookId, int borrowDays) {
}
