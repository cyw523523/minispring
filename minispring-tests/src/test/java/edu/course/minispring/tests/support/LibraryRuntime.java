package edu.course.minispring.tests.support;

import edu.course.library.AuditListener;
import edu.course.library.Book;
import edu.course.library.BookStatus;
import edu.course.library.BorrowEventPublisher;
import edu.course.library.BorrowPolicyRouter;
import edu.course.library.BorrowRecordStore;
import edu.course.library.LibraryOperations;
import edu.course.library.LibraryService;
import edu.course.library.NoticeListener;
import edu.course.library.StandardBorrowWorkflow;
import edu.course.library.notice.LegacySmsClient;
import edu.course.library.notice.SmsNoticeAdapter;
import edu.course.minispring.aop.InvocationRecorder;
import edu.course.minispring.core.MiniApplicationContext;
import edu.course.minispring.core.ScopeType;

/**
 * 图书借阅的集成装配夹具：把 demo-library 的全部协作对象按类型显式注册进 MiniSpring，
 * 再通过 {@link LibraryOperations} 接口驱动业务，验证“容器装配 + 业务规则 + 事件 + 通知渠道替换 + AOP”。
 *
 * <p>本夹具固定了业务模块必须提供的契约（测试先行，成员 4 与成员 3 按此实现）：
 * <ul>
 *   <li>{@code BookCatalog}：接口，{@code void add(Book)}、{@code Book find(String)}；</li>
 *   <li>{@code Book}：单 public 构造器 {@code Book(String bookId, String title, BookStatus initialStatus)}，
 *       并提供 {@code bookId()} 与 {@code status()}；</li>
 *   <li>{@code BorrowRecordStore}、{@code BorrowPolicyRouter}、{@code StandardBorrowWorkflow}、
 *       {@code NoticeListener}、{@code AuditListener}、{@code LibraryService}：均为只有一个 public 构造器、
 *       可由容器反射创建并完成构造器注入的类；</li>
 *   <li>{@code BorrowEventPublisher}：提供 {@code addListener(BorrowEventListener)}，
 *       允许装配入口显式登记通知与审计两个监听器；</li>
 *   <li>{@code AuditListener}：实现 {@code BorrowEventListener}，并提供 {@code int getAuditCount()} 供断言；</li>
 *   <li>{@code LibraryService}：实现 {@code LibraryOperations}，借阅方法标注 {@code @Monitored}；</li>
 *   <li>{@code SmsNoticeAdapter}：构造器接收 {@code LegacySmsClient}，实现 {@code notice.NoticeSender}。</li>
 * </ul>
 */
public final class LibraryRuntime implements AutoCloseable {

    private final MiniApplicationContext context;
    private final InvocationRecorder recorder;
    private final TestBookCatalog catalog;
    private final RecordingLibraryNoticeSender recordingNoticeSender;
    private final LegacySmsClient legacySmsClient;
    private final AuditListener auditListener;
    private final LibraryOperations library;

    private LibraryRuntime(
            MiniApplicationContext context,
            InvocationRecorder recorder,
            TestBookCatalog catalog,
            RecordingLibraryNoticeSender recordingNoticeSender,
            LegacySmsClient legacySmsClient,
            AuditListener auditListener,
            LibraryOperations library
    ) {
        this.context = context;
        this.recorder = recorder;
        this.catalog = catalog;
        this.recordingNoticeSender = recordingNoticeSender;
        this.legacySmsClient = legacySmsClient;
        this.auditListener = auditListener;
        this.library = library;
    }

    /**
     * 邮件渠道装配：以可观察替身替换真实邮件发送器，其余对象全部由 MiniSpring 管理。
     */
    public static LibraryRuntime withRecordingNoticeSender() {
        MiniApplicationContext context = new MiniApplicationContext();
        InvocationRecorder recorder = context.getInvocationRecorder();
        registerCollaborators(context);
        context.register("noticeSender", RecordingLibraryNoticeSender.class, ScopeType.SINGLETON);
        startAndWireListeners(context);

        return new LibraryRuntime(
                context,
                recorder,
                context.getBean(TestBookCatalog.class),
                context.getBean(RecordingLibraryNoticeSender.class),
                null,
                context.getBean(AuditListener.class),
                context.getBean(LibraryOperations.class));
    }

    /**
     * 短信渠道装配：不改借阅主流程与监听器，只把 NoticeSender 的实现替换为适配器。
     */
    public static LibraryRuntime withSmsAdapter() {
        MiniApplicationContext context = new MiniApplicationContext();
        InvocationRecorder recorder = context.getInvocationRecorder();
        registerCollaborators(context);
        context.register("legacySmsClient", LegacySmsClient.class, ScopeType.SINGLETON);
        context.register("noticeSender", SmsNoticeAdapter.class, ScopeType.SINGLETON);
        startAndWireListeners(context);

        return new LibraryRuntime(
                context,
                recorder,
                context.getBean(TestBookCatalog.class),
                null,
                context.getBean(LegacySmsClient.class),
                context.getBean(AuditListener.class),
                context.getBean(LibraryOperations.class));
    }

    private static void registerCollaborators(MiniApplicationContext context) {
        context.register("bookCatalog", TestBookCatalog.class, ScopeType.SINGLETON);
        context.register("borrowRecordStore", BorrowRecordStore.class, ScopeType.SINGLETON);
        context.register("borrowEventPublisher", BorrowEventPublisher.class, ScopeType.SINGLETON);
        context.register("borrowPolicyRouter", BorrowPolicyRouter.class, ScopeType.SINGLETON);
        context.register("standardBorrowWorkflow", StandardBorrowWorkflow.class, ScopeType.SINGLETON);
        context.register("noticeListener", NoticeListener.class, ScopeType.SINGLETON);
        context.register("auditListener", AuditListener.class, ScopeType.SINGLETON);
        context.register("libraryService", LibraryService.class, ScopeType.SINGLETON);
    }

    private static void startAndWireListeners(MiniApplicationContext context) {
        context.start();
        BorrowEventPublisher publisher = context.getBean(BorrowEventPublisher.class);
        publisher.addListener(context.getBean(NoticeListener.class));
        publisher.addListener(context.getBean(AuditListener.class));
    }

    public void addBook(String bookId, String title, BookStatus status) {
        catalog.add(new Book(bookId, title, status));
    }

    public LibraryOperations library() {
        return library;
    }

    public AuditListener auditListener() {
        return auditListener;
    }

    public RecordingLibraryNoticeSender recordingNoticeSender() {
        return recordingNoticeSender;
    }

    public LegacySmsClient legacySmsClient() {
        return legacySmsClient;
    }

    public InvocationRecorder recorder() {
        return recorder;
    }

    public MiniApplicationContext context() {
        return context;
    }

    @Override
    public void close() {
        context.close();
    }
}
