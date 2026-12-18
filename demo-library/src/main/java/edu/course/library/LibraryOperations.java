package edu.course.library;
/**
 * 图书借阅业务对外接口（B07：由 MiniSpring 创建/注入并对指定借阅方法进行 @Monitored 动态代理增强）。
 */
public interface LibraryOperations {
    int borrowBook(String borrowerId, ReaderType readerType, String bookId);
    void returnBook(String bookId);


    BookStatus getBookStatus(String bookId);
    int getBorrowRecordCount();
}
