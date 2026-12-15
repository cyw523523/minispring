package edu.course.library;

/**
 * 成功借阅记录（不可变）。
 *
 * @param borrowerId 借阅人编号
 * @param readerType 借阅人身份
 * @param bookId     图书编号
 * @param borrowDays 借期天数
 */
public record BorrowRecord(String borrowerId, ReaderType readerType, String bookId, int borrowDays) {
}
