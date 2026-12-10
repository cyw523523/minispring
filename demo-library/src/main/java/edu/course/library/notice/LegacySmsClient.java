package edu.course.library.notice;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 不可修改公开接口的第三方模拟短信组件（严格遵守任务书第 6.2 节）。
 * 严禁修改类声明（public final class）与公开方法签名（public boolean pushText(String phone, String text)）。
 */
public final class LegacySmsClient {

    public record SmsPushRecord(String phone, String text, boolean succeeded) {
    }

    private final boolean shouldSucceed;
    private final List<SmsPushRecord> records = new ArrayList<>();

    public LegacySmsClient() {
        this(true);
    }

    private LegacySmsClient(boolean shouldSucceed) {
        this.shouldSucceed = shouldSucceed;
    }

    /**
     * 供单元测试构造模拟短信网关返回 false 的实例，同时保持本类恰好只有一个 public 构造器以便容器管理。
     */
    public static LegacySmsClient failingClient() {
        return new LegacySmsClient(false);
    }

    public boolean pushText(String phone, String text) {
        // 模拟短信网关并记录调用；不接入真实网络
        records.add(new SmsPushRecord(phone, text, shouldSucceed));
        return shouldSucceed;
    }

    public List<SmsPushRecord> getRecords() {
        return Collections.unmodifiableList(new ArrayList<>(records));
    }

    public int getPushCount() {
        return records.size();
    }
}
