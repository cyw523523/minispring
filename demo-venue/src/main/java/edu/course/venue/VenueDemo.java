package edu.course.venue;

import edu.course.minispring.core.MiniApplicationContext;

import java.lang.reflect.Proxy;

import static edu.course.minispring.core.ScopeType.SINGLETON;

public final class VenueDemo {
    public static void main(String[] args) {
        try (var context = new MiniApplicationContext()) {
            context.register("venueStore", VenueStore.class, SINGLETON);
            context.register("campusNotice", CampusNoticeSender.class, SINGLETON);
            context.register("emailNotice", EmailNoticeSender.class, SINGLETON);
            context.register("venueService", VenueService.class, SINGLETON);
            context.start();

            VenueOperations venue = context.getBean(VenueOperations.class);
            System.out.println(venue.reserve("A-801", "教学楼 201", "小林"));
            System.out.println("登记记录 " + context.getBean(VenueStore.class).getRecords());
            System.out.println("邮件 " + context.getBean(EmailNoticeSender.class).getRecords());
            System.out.println("校内通知 " + context.getBean(CampusNoticeSender.class).getRecords());
            System.out.println("单例代理 " + (Proxy.isProxyClass(venue.getClass())
                    && venue == context.getBean(VenueOperations.class)));
            System.out.println("调用顺序 " + context.getInvocationRecorder().getPhases());
        }
    }
}
