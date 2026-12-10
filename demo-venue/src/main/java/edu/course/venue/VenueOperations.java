package edu.course.venue;

/**
 * 场地登记业务对外接口（由 MiniSpring 通过 JDK 动态代理对外暴露）。
 */
public interface VenueOperations {

    /**
     * 登记场地并返回回执（格式："场地已登记:activityId:room"）。
     */
    String reserve(String activityId, String room, String leader);

    /**
     * 查询当前已登记总数。
     */
    int getRegisteredCount();
}
