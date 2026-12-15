package edu.course.library.notice;

import edu.course.library.AuditListener;
import edu.course.library.Book;
import edu.course.library.BookCatalog;
import edu.course.library.BookStatus;
import edu.course.library.BorrowEventPublisher;
import edu.course.library.LibraryOperations;
import edu.course.library.NoticeListener;
import edu.course.library.ReaderType;
import edu.course.minispring.core.MiniApplicationContext;

import static edu.course.minispring.core.ScopeType.SINGLETON;

public final class LibraryDemo {
    public static void main(String[] args) {
        if (args.length != 1 || !(args[0].equals("email") || args[0].equals("sms"))) {
            throw new IllegalArgumentException("请选择通知渠道 email 或 sms");
        }
        boolean sms = args[0].equals("sms");
        try (var context = new MiniApplicationContext()) {
            context.scan("edu.course.library");
            if (sms) {
                context.register("legacySmsClient", LegacySmsClient.class, SINGLETON);
                context.register("noticeSender", SmsNoticeAdapter.class, SINGLETON);
            } else {
                context.register("noticeSender", EmailNoticeSender.class, SINGLETON);
            }
            context.start();

            var publisher = context.getBean(BorrowEventPublisher.class);
            publisher.addListener(context.getBean(NoticeListener.class));
            var audit = context.getBean(AuditListener.class);
            publisher.addListener(audit);
            context.getBean(BookCatalog.class).add(new Book("B-001", "设计模式", BookStatus.AVAILABLE));

            var library = context.getBean(LibraryOperations.class);
            int days = library.borrowBook("S-001", ReaderType.STUDENT, "B-001");
            System.out.println("借期 " + days + " 天，状态 " + library.getBookStatus("B-001"));
            System.out.println("审计次数 " + audit.getAuditCount());
            System.out.println(sms ? context.getBean(LegacySmsClient.class).getRecords()
                    : context.getBean(EmailNoticeSender.class).getRecords());
            library.returnBook("B-001");
            System.out.println("归还后 " + library.getBookStatus("B-001"));
        }
    }
}
