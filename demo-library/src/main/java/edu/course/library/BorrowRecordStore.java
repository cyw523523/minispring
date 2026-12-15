package edu.course.library;

import edu.course.minispring.annotation.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 成功借阅记录仓储（纯内存）：只有借阅**提交成功**才追加，借阅被拒绝或归还都不会改变记录。
 */
@Component
public final class BorrowRecordStore {

    private final List<BorrowRecord> records = new ArrayList<>();

    /**
     * 追加一条成功借阅记录。
     */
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
