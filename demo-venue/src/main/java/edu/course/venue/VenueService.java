package edu.course.venue;

import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.annotation.Qualifier;

public final class VenueService implements VenueOperations {
    private final VenueStore store;
    private final NoticeSender sender;

    public VenueService(VenueStore store, @Qualifier("emailNotice") NoticeSender sender) {
        this.store = store;
        this.sender = sender;
    }

    @Override
    @Monitored
    public String reserve(String activityId, String room, String leader) {
        String registration = activityId + ":" + room;
        store.save(registration);
        String receipt = "场地已登记:" + registration;
        sender.send(leader, receipt);
        return receipt;
    }

    @Override
    public int getRegisteredCount() {
        return store.size();
    }
}
