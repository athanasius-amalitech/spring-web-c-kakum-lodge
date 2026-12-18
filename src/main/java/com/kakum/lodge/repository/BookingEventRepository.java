package com.kakum.lodge.repository;

import com.kakum.lodge.model.BookingEvent;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Repository;

@Repository
public class BookingEventRepository {

    private final Map<Long, List<BookingEvent>> eventsByBookingId = new ConcurrentHashMap<>();

    public void append(BookingEvent event) {
        eventsByBookingId
                .computeIfAbsent(event.snapshot().getId(), id -> new CopyOnWriteArrayList<>())
                .add(event);
    }

    public List<BookingEvent> findByBookingId(Long bookingId) {
        return List.copyOf(eventsByBookingId.getOrDefault(bookingId, List.of()));
    }
}
