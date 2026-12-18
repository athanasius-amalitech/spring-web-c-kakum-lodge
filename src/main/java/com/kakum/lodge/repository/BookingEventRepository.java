package com.kakum.lodge.repository;

import com.kakum.lodge.model.BookingEvent;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Repository;

@Repository
public class BookingEventRepository {

    private final List<BookingEvent> events = new CopyOnWriteArrayList<>();

    public void append(BookingEvent event) {
        events.add(event);
    }

    public List<BookingEvent> findByBookingId(Long bookingId) {
        return events.stream()
                .filter(e -> e.snapshot().getId().equals(bookingId))
                .toList();
    }
}
