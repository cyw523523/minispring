package edu.course.minispring.tests;

import edu.course.library.BookStatus;
import edu.course.library.BorrowRejectedException;
import edu.course.library.LibraryOperations;
import edu.course.library.ReaderType;
import edu.course.library.notice.LegacySmsClient;
import edu.course.library.notice.NoticeSendException;
import edu.course.library.notice.SmsNoticeAdapter;
import edu.course.minispring.tests.support.LibraryRuntime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 业务验收：T15–T17 与业务情境 L08。
 *
 * <p>这些用例把图书借阅当作独立业务来验证（借期规则、状态转换、失败不产生副作用、
 * 事件触发一次、短信适配器返回值映射），与框架正确性分开，避免“业务跑通就代表框架正确”。
 */
public class LibraryBusinessAcceptanceTest {

    private static final String STUDENT = "S-2024-001";
    private static final String TEACHER = "T-2024-001";

    private LibraryRuntime newLibrary() {
        LibraryRuntime runtime = LibraryRuntime.withRecordingNoticeSender();
        runtime.addBook("B-001", "Java 程序设计", BookStatus.AVAILABLE);
        runtime.addBook("B-002", "软件工程导论", BookStatus.AVAILABLE);
        runtime.addBook("B-003", "维修中的旧书", BookStatus.MAINTENANCE);
        return runtime;
    }

    // ---------- T15 ----------

    @Test
    @DisplayName("T15 学生借 AVAILABLE 图书：14 天、转为 BORROWED、记录 +1")
    void t15_studentBorrowsForFourteenDays() {
        try (LibraryRuntime runtime = newLibrary()) {
            LibraryOperations library = runtime.library();

            int days = library.borrowBook(STUDENT, ReaderType.STUDENT, "B-001");

            assertEquals(14, days, "B01：学生借期 14 天");
            assertEquals(BookStatus.BORROWED, library.getBookStatus("B-001"), "B03：借出后转为 BORROWED");
            assertEquals(1, library.getBorrowRecordCount(), "B03：成功借阅新增一条记录");
        }
    }

    @Test
    @DisplayName("T15 教师借 AVAILABLE 图书：30 天、转为 BORROWED、记录 +1")
    void t15_teacherBorrowsForThirtyDays() {
        try (LibraryRuntime runtime = newLibrary()) {
            LibraryOperations library = runtime.library();

            int days = library.borrowBook(TEACHER, ReaderType.TEACHER, "B-002");

            assertEquals(30, days, "B01：教师借期 30 天");
            assertEquals(BookStatus.BORROWED, library.getBookStatus("B-002"));
            assertEquals(1, library.getBorrowRecordCount());
        }
    }

    @Test
    @DisplayName("T15 对 BORROWED 与 MAINTENANCE 借阅均拒绝，状态与记录不变")
    void t15_rejectsBorrowedAndMaintenanceBookWithoutSideEffects() {
        try (LibraryRuntime runtime = newLibrary()) {
            LibraryOperations library = runtime.library();
            library.borrowBook(STUDENT, ReaderType.STUDENT, "B-001");

            assertThrows(BorrowRejectedException.class,
                    () -> library.borrowBook(TEACHER, ReaderType.TEACHER, "B-001"),
                    "B04：已借出的图书不得再次借阅");
            assertEquals(BookStatus.BORROWED, library.getBookStatus("B-001"));
            assertEquals(1, library.getBorrowRecordCount());

            assertThrows(BorrowRejectedException.class,
                    () -> library.borrowBook(TEACHER, ReaderType.TEACHER, "B-003"),
                    "B04：维修中的图书不得借出");
            assertEquals(BookStatus.MAINTENANCE, library.getBookStatus("B-003"));
            assertEquals(1, library.getBorrowRecordCount(), "被拒绝的操作不得新增记录");
        }
    }

    @Test
    @DisplayName("T15 BORROWED 图书归还后恢复 AVAILABLE，可再次借阅")
    void t15_returnedBookBecomesAvailableAgain() {
        try (LibraryRuntime runtime = newLibrary()) {
            LibraryOperations library = runtime.library();
            library.borrowBook(STUDENT, ReaderType.STUDENT, "B-001");

            library.returnBook("B-001");
            assertEquals(BookStatus.AVAILABLE, library.getBookStatus("B-001"), "B05：归还后恢复 AVAILABLE");

            int days = library.borrowBook(TEACHER, ReaderType.TEACHER, "B-001");
            assertEquals(30, days, "恢复 AVAILABLE 后可以被再次借阅");
        }
    }

    // ---------- T16 ----------

    @Test
    @DisplayName("T16 借阅成功只发布一次事件，通知与审计各触发一次")
    void t16_successPublishesEventToBothListenersOnce() {
        try (LibraryRuntime runtime = newLibrary()) {
            runtime.library().borrowBook(STUDENT, ReaderType.STUDENT, "B-001");

            assertEquals(1, runtime.recordingNoticeSender().getCallCount(), "B06：通知监听器收到一次");
            assertEquals(1, runtime.auditListener().getAuditCount(), "B06：审计监听器收到一次");

            assertEquals(STUDENT, runtime.recordingNoticeSender().getRecipients().get(0),
                    "通知接收者应为借阅者标识");
            assertTrue(runtime.recordingNoticeSender().getMessages().get(0).contains("B-001"),
                    "通知正文应说明被借阅的图书");
        }
    }

    @Test
    @DisplayName("T16 借阅失败不发布成功事件，两个监听器都不触发")
    void t16_failurePublishesNoEvent() {
        try (LibraryRuntime runtime = newLibrary()) {
            runtime.library().borrowBook(STUDENT, ReaderType.STUDENT, "B-001");

            assertThrows(BorrowRejectedException.class,
                    () -> runtime.library().borrowBook(STUDENT, ReaderType.STUDENT, "B-001"));

            assertEquals(1, runtime.recordingNoticeSender().getCallCount(),
                    "只有第一次成功借阅触发通知，失败不得追加通知");
            assertEquals(1, runtime.auditListener().getAuditCount(),
                    "失败不得追加审计事件");
        }
    }

    // ---------- T17 / L08 ----------

    @Test
    @DisplayName("T17 短信适配器调用第三方 pushText，成功时返回 true 且只调用一次")
    void t17_adapterDelegatesToLegacyClient() {
        LegacySmsClient legacy = new LegacySmsClient();
        SmsNoticeAdapter adapter = new SmsNoticeAdapter(legacy);

        adapter.send("13800000000", "图书已借出:B-001");

        assertEquals(1, legacy.getPushCount(), "适配器每次 send 只调用一次 pushText");
        LegacySmsClient.SmsPushRecord record = legacy.getRecords().get(0);
        assertEquals("13800000000", record.phone());
        assertEquals("图书已借出:B-001", record.text());
        assertTrue(record.succeeded());
    }

    @Test
    @DisplayName("L08 第三方 pushText 返回 false 时适配器抛出可识别通知异常")
    void l08_adapterThrowsWhenThirdPartyReturnsFalse() {
        LegacySmsClient legacy = LegacySmsClient.failingClient();
        SmsNoticeAdapter adapter = new SmsNoticeAdapter(legacy);

        assertThrows(NoticeSendException.class,
                () -> adapter.send("13800000000", "图书已借出:B-001"),
                "false 必须映射为明确的通知失败异常，而不是静默忽略");
        assertEquals(1, legacy.getPushCount());
    }
}
