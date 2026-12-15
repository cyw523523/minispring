package edu.course.venue;

import java.util.ArrayList;
import java.util.List;

public final class VenueStore {
    private final List<String> registrations = new ArrayList<>();

    public void save(String registration) {
        registrations.add(registration);
    }

    public int size() {
        return registrations.size();
    }

    public List<String> getRecords() {
        return List.copyOf(registrations);
    }
}
