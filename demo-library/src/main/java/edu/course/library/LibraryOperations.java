package edu.course.library;

/**
 * 图书借阅业务对外接口（B07：由 MiniSpring 创建/注入并对指定借阅方法进行 @Monitored 动态代理增强）。
 */
public interface LibraryOperations {

    /**
     * 执行借阅，返回本次借阅天数（STUDENT=14, TEACHER=30）；状态不合法时抛出明确业务异常。
     */
    int borrowBook(String borrowerId, ReaderType readerType, String bookId);

    /**
     * 执行归还（仅 BORROWED 可归还并恢复 AVAILABLE）；其他状态归还抛出明确业务异常。
     */
    void returnBook(String bookId);

    /**
     * 查询图书当前状态。
     */
    BookStatus getBookStatus(String bookId);

    /**
     * 查询成功借阅记录总数。
     */
    int getBorrowRecordCount();
}
