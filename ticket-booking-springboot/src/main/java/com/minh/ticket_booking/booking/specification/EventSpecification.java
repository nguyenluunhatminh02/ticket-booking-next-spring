package com.minh.ticket_booking.booking.specification;

import com.minh.ticket_booking.booking.entity.Event;
import com.minh.ticket_booking.booking.entity.enums.EventCategory;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.List;

/**
 * JPA Specification pattern for composable, type-safe Event queries.
 * Each method returns a null-safe Specification that can be combined with and/or.
 *
 * Usage:
 *   Specification<Event> spec = Specification.where(hasStatusIn(statuses))
 *       .and(hasCategory(category))
 *       .and(inCity(city))
 *       .and(afterDate(fromDate))
 *       .and(beforeDate(toDate));
 *   eventRepository.findAll(spec, pageable);
 *
 * New filters are trivial one-liner additions without touching existing queries.
 */
public final class EventSpecification {

    private EventSpecification() {
        // Utility class — prevent instantiation
    }

    public static Specification<Event> hasStatusIn(List<EventStatus> statuses) {
        return (root, query, cb) -> {
            if (statuses == null || statuses.isEmpty()) return null;
            return root.get("status").in(statuses);
        };
    }

    public static Specification<Event> hasCategory(EventCategory category) {
        return (root, query, cb) -> {
            if (category == null) return null;
            return cb.equal(root.get("category"), category);
        };
    }

    public static Specification<Event> inCity(String city) {
        return (root, query, cb) -> {
            if (city == null || city.isBlank()) return null;
            return cb.equal(root.join("venue").get("city"), city);
        };
    }

    public static Specification<Event> afterDate(Instant fromDate) {
        return (root, query, cb) -> {
            if (fromDate == null) return null;
            return cb.greaterThanOrEqualTo(root.get("eventDate"), fromDate);
        };
    }

    public static Specification<Event> beforeDate(Instant toDate) {
        return (root, query, cb) -> {
            if (toDate == null) return null;
            return cb.lessThanOrEqualTo(root.get("eventDate"), toDate);
        };
    }

    public static Specification<Event> hasArtist(String artistName) {
        return (root, query, cb) -> {
            if (artistName == null || artistName.isBlank()) return null;
            return cb.like(cb.lower(root.get("artistName")),
                    "%" + artistName.toLowerCase() + "%");
        };
    }

    public static Specification<Event> createdBy(java.util.UUID userId) {
        return (root, query, cb) -> {
            if (userId == null) return null;
            return cb.equal(root.get("createdBy").get("id"), userId);
        };
    }
}
