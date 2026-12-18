package edu.course.library;
/*
 * 图书目录抽象：业务只依赖本接口
 */
public interface BookCatalog {

    void add(Book book);
    Book find(String bookId);
}
