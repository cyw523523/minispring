package edu.course.library;

import edu.course.library.strategy.BorrowPolicy;
import edu.course.library.strategy.StudentBorrowPolicy;
import edu.course.library.strategy.TeacherBorrowPolicy;
import edu.course.minispring.annotation.Component;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * 借阅策略路由：按 {@link ReaderType} 分发到具体 {@link BorrowPolicy} 策略对象（B01）。
 *
 * <p>容器只支持唯一 public 构造器且不注入值类型，因此策略对象在内部登记；
 * 登记表对调用方只读，扩展新身份只需在此集中登记一种策略。
 */
@Component
public final class BorrowPolicyRouter {

    private final Map<ReaderType, BorrowPolicy> policies;

    public BorrowPolicyRouter() {
        this(new StudentBorrowPolicy(), new TeacherBorrowPolicy());
    }

    BorrowPolicyRouter(BorrowPolicy studentPolicy, BorrowPolicy teacherPolicy) {
        EnumMap<ReaderType, BorrowPolicy> map = new EnumMap<>(ReaderType.class);
        map.put(ReaderType.STUDENT, studentPolicy);
        map.put(ReaderType.TEACHER, teacherPolicy);
        this.policies = Collections.unmodifiableMap(map);
    }

    /**
     * 取得该读者身份对应的策略。
     *
     * @throws BorrowRejectedException 身份为 null 或没有已登记策略
     */
    public BorrowPolicy policyFor(ReaderType readerType) {
        if (readerType == null) {
            throw new BorrowRejectedException("NO_POLICY_FOR_READER_TYPE:null");
        }
        BorrowPolicy policy = policies.get(readerType);
        if (policy == null) {
            throw new BorrowRejectedException("NO_POLICY_FOR_READER_TYPE:" + readerType);
        }
        return policy;
    }
}
