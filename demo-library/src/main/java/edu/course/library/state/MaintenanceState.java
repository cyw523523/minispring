package edu.course.library.state;

import edu.course.library.BookStatus;

/**
 * 维修状态：借出与归还都被拒绝（B04、B05），状态保持不变。
 *
 * 本状态不覆写任何动作
 */
public final class MaintenanceState extends BaseBookState {

    @Override
    public BookStatus status() {
        return BookStatus.MAINTENANCE;
    }
}
