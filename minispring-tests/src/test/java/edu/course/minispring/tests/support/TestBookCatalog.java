package edu.course.minispring.tests.support;

import edu.course.library.Book;
import edu.course.library.BookCatalog;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 内存图书目录的测试实现（实现 demo-library 的 BookCatalog 接口）。
 *
 * <p>图书属于领域数据对象，按任务书允许由业务代码直接创建；
 * 测试通过本类向容器中的目录写入初始藏书，不要求图书本身注册为 Bean。
 */
public class TestBookCatalog implements BookCatalog {

    private final Map<String, Book> books = new LinkedHashMap<>();

    @Override
    public void add(Book book) {
        books.put(book.bookId(), book);
    }

    @Override
    public Book find(String bookId) {
        return books.get(bookId);
    }
}
