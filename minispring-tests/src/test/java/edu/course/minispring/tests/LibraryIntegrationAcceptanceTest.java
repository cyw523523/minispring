package edu.course.minispring.tests;

import edu.course.library.BookStatus;
import edu.course.library.BorrowRejectedException;
import edu.course.library.LibraryOperations;
import edu.course.library.ReaderType;
import edu.course.library.notice.LegacySmsClient;
import edu.course.minispring.aop.InvocationPhase;
import edu.course.minispring.core.MiniApplicationContext;
import edu.course.minispring.tests.support.LibraryRuntime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 框架—业务集成验收：T18 与业务情境 L01–L07。
 *
 * <p>全部对象由 MiniSpring 按类型装配，测试只面向 {@code LibraryOperations} 接口，
 * 说明接入第二个业务系统不需要修改 minispring-core。
 */
public class LibraryIntegrationAcceptanceTest {

    private static final String STUDENT = "S-2024-001";
    private static final String TEACHER = "T-2024-001";

    private LibraryRuntime newLibrary() {
        LibraryRuntime runtime = LibraryRuntime.withRecordingNoticeSender();
        runtime.addBook("B-001", "Java 程序设计", BookStatus.AVAILABLE);
        runtime.addBook("B-002", "软件工程导论", BookStatus.AVAILABLE);
        runtime.addBook("B-003", "维修中的旧书", BookStatus.MAINTENANCE);
        return runtime;
    }

    private LibraryRuntime newSmsLibrary() {
        LibraryRuntime runtime = LibraryRuntime.withSmsAdapter();
        runtime.addBook("B-001", "Java 程序设计", BookStatus.AVAILABLE);
        return runtime;
    }

    @Test
    @DisplayName("L01 学生借 AVAILABLE 图书：成功、14 天、BORROWED、记录 +1、两监听器各一次")
    void l01_studentBorrowsAvailableBook() {
        try (LibraryRuntime runtime = newLibrary()) {
            LibraryOperations library = runtime.library();

            assertEquals(14, library.borrowBook(STUDENT, ReaderType.STUDENT, "B-001"));
            assertEquals(BookStatus.BORROWED, library.getBookStatus("B-001"));
            assertEquals(1, library.getBorrowRecordCount());
            assertEquals(1, runtime.recordingNoticeSender().getCallCount());
            assertEquals(1, runtime.auditListener().getAuditCount());
        }
    }

    @Test
    @DisplayName("L02 教师借另一本 AVAILABLE 图书：成功、30 天、BORROWED、记录 +1")
    void l02_teacherBorrowsAnotherAvailableBook() {
        try (LibraryRuntime runtime = newLibrary()) {
            LibraryOperations library = runtime.library();

            assertEquals(30, library.borrowBook(TEACHER, ReaderType.TEACHER, "B-002"));
            assertEquals(BookStatus.BORROWED, library.getBookStatus("B-002"));
            assertEquals(1, library.getBorrowRecordCount());
            assertEquals(1, runtime.recordingNoticeSender().getCallCount());
            assertEquals(1, runtime.auditListener().getAuditCount());
        }
    }

    @Test
    @DisplayName("L03 再借 BORROWED 图书：拒绝、状态与记录不变、无成功事件")
    void l03_borrowingBorrowedBookIsRejected() {
        try (LibraryRuntime runtime = newLibrary()) {
            LibraryOperations library = runtime.library();
            library.borrowBook(STUDENT, ReaderType.STUDENT, "B-001");

            assertThrows(BorrowRejectedException.class,
                    () -> library.borrowBook(TEACHER, ReaderType.TEACHER, "B-001"));

            assertEquals(BookStatus.BORROWED, library.getBookStatus("B-001"));
            assertEquals(1, library.getBorrowRecordCount());
            assertEquals(1, runtime.recordingNoticeSender().getCallCount(), "失败不得再发布成功事件");
            assertEquals(1, runtime.auditListener().getAuditCount());
        }
    }

    @Test
    @DisplayName("L04 借 MAINTENANCE 图书：拒绝、状态与记录不变、无成功事件")
    void l04_borrowingMaintenanceBookIsRejected() {
        try (LibraryRuntime runtime = newLibrary()) {
            LibraryOperations library = runtime.library();

            assertThrows(BorrowRejectedException.class,
                    () -> library.borrowBook(STUDENT, ReaderType.STUDENT, "B-003"));

            assertEquals(BookStatus.MAINTENANCE, library.getBookStatus("B-003"));
            assertEquals(0, library.getBorrowRecordCount());
            assertEquals(0, runtime.recordingNoticeSender().getCallCount());
            assertEquals(0, runtime.auditListener().getAuditCount());
        }
    }

    @Test
    @DisplayName("L05 归还 BORROWED 图书：恢复 AVAILABLE，可再次借阅")
    void l05_returnRestoresAvailability() {
        try (LibraryRuntime runtime = newLibrary()) {
            LibraryOperations library = runtime.library();
            library.borrowBook(STUDENT, ReaderType.STUDENT, "B-001");

            library.returnBook("B-001");
            assertEquals(BookStatus.AVAILABLE, library.getBookStatus("B-001"));

            assertEquals(30, library.borrowBook(TEACHER, ReaderType.TEACHER, "B-001"));
            assertEquals(BookStatus.BORROWED, library.getBookStatus("B-001"));
        }
    }

    @Test
    @DisplayName("L06 通过容器获取 LibraryOperations 调用被监控方法：业务执行一次、拦截器轨迹正确")
    void l06_monitoredMethodInvocationThroughContainer() {
        try (LibraryRuntime runtime = newLibrary()) {
            MiniApplicationContext ctx = runtime.context();

            LibraryOperations first = ctx.getBean(LibraryOperations.class);
            LibraryOperations second = ctx.getBean(LibraryOperations.class);
            assertSame(first, second, "singleton 对外返回同一个代理");
            assertTrue(Proxy.isProxyClass(first.getClass()), "LibraryOperations 必须由 JDK 代理提供");

            runtime.recorder().clear();
            assertEquals(14, first.borrowBook(STUDENT, ReaderType.STUDENT, "B-001"));

            assertEquals(List.of(
                            InvocationPhase.LOG_ENTER,
                            InvocationPhase.TIMER_START,
                            InvocationPhase.TARGET,
                            InvocationPhase.TIMER_END,
                            InvocationPhase.LOG_EXIT),
                    runtime.recorder().getPhases());
            assertEquals(1, first.getBorrowRecordCount(), "业务目标只执行一次");
        }
    }

    @Test
    @DisplayName("L07 切换到短信适配器后借阅成功：收件人、正文正确，pushText 只调用一次")
    void l07_smsAdapterReceivesBorrowNotice() {
        try (LibraryRuntime runtime = newSmsLibrary()) {
            runtime.library().borrowBook(STUDENT, ReaderType.STUDENT, "B-001");

            LegacySmsClient legacy = runtime.legacySmsClient();
            assertEquals(1, legacy.getPushCount());

            LegacySmsClient.SmsPushRecord record = legacy.getRecords().get(0);
            assertEquals(STUDENT, record.phone(), "短信接收者应为借阅者标识");
            assertTrue(record.text().contains("B-001"), "短信正文应包含图书编号");
        }
    }

    @Test
    @DisplayName("T18 不修改 minispring-core 即可装配图书借阅与短信适配器，且 AOP 仍生效")
    void t18_libraryWithSmsAdapterIsAssembledWithoutCoreChanges() {
        try (LibraryRuntime runtime = newSmsLibrary()) {
            int days = runtime.library().borrowBook(TEACHER, ReaderType.TEACHER, "B-001");

            assertEquals(30, days);
            assertEquals(BookStatus.BORROWED, runtime.library().getBookStatus("B-001"));
            assertEquals(1, runtime.legacySmsClient().getPushCount(), "通知渠道替换后第三方接口被调用");
            assertEquals(5, runtime.recorder().getPhases().size(), "更换通知渠道不得破坏 @Monitored 增强");
        }
    }
}
