package edu.course.library;

import edu.course.minispring.annotation.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 进程内图书目录（{@link BookCatalog} 的正式实现）：全部数据驻留内存，进程退出即丢失。
 */
@Component
public final class BookStore implements BookCatalog {

    private final Map<String, Book> books = new LinkedHashMap<>();

    @Override
    public void add(Book book) {
        if (book == null) {
            throw new IllegalArgumentException("INVALID_ARGUMENT:book");
        }
        String bookId = book.bookId();
        if (books.putIfAbsent(bookId, book) != null) {
            throw new IllegalArgumentException("BOOK_ALREADY_EXISTS:" + bookId);
        }
    }

    @Override
    public Book find(String bookId) {
        return (bookId == null) ? null : books.get(bookId);
    }

    public int size() {
        return books.size();
    }
}
