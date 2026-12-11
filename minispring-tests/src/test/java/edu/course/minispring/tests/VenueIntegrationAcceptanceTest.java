package edu.course.minispring.tests;

import edu.course.minispring.aop.InvocationPhase;
import edu.course.minispring.core.MiniApplicationContext;
import edu.course.minispring.core.ScopeType;
import edu.course.minispring.tests.support.RecordingVenueNoticeSender;
import edu.course.venue.VenueOperations;
import edu.course.venue.VenueService;
import edu.course.venue.VenueStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 框架—业务集成验收：T14 与业务情境 V01–V02。
 *
 * <p>本类固定 demo-venue 的装配契约：
 * {@code VenueStore}（单一 public 构造器）、{@code VenueService implements VenueOperations}
 * （单一 public 构造器，第二个参数为 {@code NoticeSender} 且标注 {@code @Qualifier("emailNotice")}）。
 * 通知实现由测试以名称 "emailNotice" 注册为可观察替身，用于验证限定符注入与通知内容。
 */
public class VenueIntegrationAcceptanceTest {

    private static final String EMAIL_NOTICE_BEAN_NAME = "emailNotice";

    private MiniApplicationContext newVenueContext() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.register("venueStore", VenueStore.class, ScopeType.SINGLETON);
        ctx.register(EMAIL_NOTICE_BEAN_NAME, RecordingVenueNoticeSender.class, ScopeType.SINGLETON);
        ctx.register("venueService", VenueService.class, ScopeType.SINGLETON);
        ctx.start();
        return ctx;
    }

    @Test
    @DisplayName("T14 场地登记经容器装配：回执、记录数、通知内容正确，监控增强生效")
    void t14_venueRegistrationThroughContainer() {
        try (MiniApplicationContext ctx = newVenueContext()) {
            VenueOperations venue = ctx.getBean(VenueOperations.class);

            String receipt = venue.reserve("A-801", "教学楼 201", "小林");

            assertEquals("场地已登记:A-801:教学楼 201", receipt, "回执格式必须与任务书完全一致");
            assertEquals(1, venue.getRegisteredCount());

            RecordingVenueNoticeSender sender = ctx.getBean(RecordingVenueNoticeSender.class);
            assertEquals(List.of("小林"), sender.getRecipients(), "通知接收者必须是活动负责人");
            assertEquals(List.of(receipt), sender.getMessages(), "通知正文必须与回执完全一致");

            assertEquals(List.of(
                            InvocationPhase.LOG_ENTER,
                            InvocationPhase.TIMER_START,
                            InvocationPhase.TARGET,
                            InvocationPhase.TIMER_END,
                            InvocationPhase.LOG_EXIT),
                    ctx.getInvocationRecorder().getPhases(),
                    "reserve 标注 @Monitored，必须经过日志与计时两层拦截器");
        }
    }

    @Test
    @DisplayName("V01 登记 A-801/教学楼 201/小林：回执、记录、邮件通知全部正确")
    void v01_registerVenueAndNotifyLeader() {
        try (MiniApplicationContext ctx = newVenueContext()) {
            VenueOperations venue = ctx.getBean(VenueOperations.class);

            String receipt = venue.reserve("A-801", "教学楼 201", "小林");
            RecordingVenueNoticeSender sender = ctx.getBean(RecordingVenueNoticeSender.class);

            assertEquals("场地已登记:A-801:教学楼 201", receipt);
            assertEquals(1, venue.getRegisteredCount(), "登记一次后记录数增加 1");
            assertEquals("小林", sender.getRecipients().get(0));
            assertEquals(receipt, sender.getMessages().get(0));
            assertEquals(1, sender.getCallCount(), "一次登记只发送一次通知");
        }
    }

    @Test
    @DisplayName("V02 两次获取场地服务接口：singleton 为同一实例且确为代理")
    void v02_twoLookupsReturnSameProxiedSingleton() {
        try (MiniApplicationContext ctx = newVenueContext()) {
            VenueOperations first = ctx.getBean(VenueOperations.class);
            VenueOperations second = ctx.getBean(VenueOperations.class);

            assertSame(first, second, "singleton 对外返回的必须是同一个代理对象");
            assertTrue(Proxy.isProxyClass(first.getClass()),
                    "@Monitored 业务必须经 JDK 动态代理对外暴露，而不是原始实现类");
        }
    }
}
