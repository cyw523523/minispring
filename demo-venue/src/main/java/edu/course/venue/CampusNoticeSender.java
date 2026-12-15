package edu.course.venue;

import java.util.ArrayList;
import java.util.List;

public final class CampusNoticeSender implements NoticeSender {
    public record CampusNotice(String recipient, String message) {}

    private final List<CampusNotice> sent = new ArrayList<>();

    @Override
    public void send(String recipient, String message) {
        sent.add(new CampusNotice(recipient, message));
    }

    public List<CampusNotice> getRecords() {
        return List.copyOf(sent);
    }
}
