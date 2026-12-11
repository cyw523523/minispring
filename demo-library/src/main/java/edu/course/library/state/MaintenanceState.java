package edu.course.library.state;

import edu.course.library.BookStatus;

/**
 * 维修状态：借出与归还都被拒绝（B04、B05），状态保持不变。
 *
 * <p>本状态不覆写任何动作，全部拒绝行为由 {@link BaseBookState} 的默认实现给出。
 */
public final class MaintenanceState extends BaseBookState {

    private static final MaintenanceState INSTANCE = new MaintenanceState();

    private MaintenanceState() {
    }

    public static MaintenanceState instance() {
        return INSTANCE;
    }

    @Override
    public BookStatus status() {
        return BookStatus.MAINTENANCE;
    }
}
