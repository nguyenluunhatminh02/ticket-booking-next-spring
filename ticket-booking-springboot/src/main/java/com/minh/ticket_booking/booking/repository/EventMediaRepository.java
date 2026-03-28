package com.minh.ticket_booking.booking.repository;

import com.minh.ticket_booking.booking.entity.EventMedia;
import com.minh.ticket_booking.booking.entity.enums.MediaType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EventMediaRepository extends JpaRepository<EventMedia, UUID> {

    List<EventMedia> findByEventIdOrderBySortOrderAsc(UUID eventId);

    List<EventMedia> findByEventIdAndMediaTypeOrderBySortOrderAsc(UUID eventId, MediaType mediaType);

    int countByEventId(UUID eventId);

    void deleteByEventId(UUID eventId);
}
