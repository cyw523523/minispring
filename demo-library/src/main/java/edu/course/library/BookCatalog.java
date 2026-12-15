package edu.course.library;

/**
 * 图书目录抽象：业务只依赖本接口，具体存储实现（内存目录或测试替身）可替换。
 */
public interface BookCatalog {

    /**
     * 登记一本图书。
     */
    void add(Book book);

    /**
     * 按编号查找图书，未登记时返回 {@code null}。
     */
    Book find(String bookId);
}
