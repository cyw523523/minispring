package edu.course.library;

import java.util.ArrayList;
import java.util.List;

import edu.course.minispring.annotation.Component;

/**
 * 成功借阅记录：只有借阅**提交成功**才追加，借阅被拒绝或归还都不会改变记录。
 */
@Component
public final class BorrowRecordStore {

    private final List<BorrowRecord> records = new ArrayList<>();

    public void append(BorrowRecord record) {
        if (record == null) {
            throw new IllegalArgumentException("INVALID_ARGUMENT:record");
        }
        records.add(record);
    }

    public int count() {
        return records.size();
    }

    public List<BorrowRecord> getRecords() {
        return List.copyOf(records);
    }
}
