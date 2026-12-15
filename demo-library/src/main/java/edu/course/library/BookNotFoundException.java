package edu.course.library;

/**
 * 图书编号未在目录中登记时抛出（入参不合法，属调用方错误）。
 */
public class BookNotFoundException extends IllegalArgumentException {

    public BookNotFoundException(String message) {
        super(message);
    }
}
