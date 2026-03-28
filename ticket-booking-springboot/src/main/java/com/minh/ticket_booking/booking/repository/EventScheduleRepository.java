package com.minh.ticket_booking.booking.repository;

import com.minh.ticket_booking.booking.entity.EventSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface EventScheduleRepository extends JpaRepository<EventSchedule, UUID> {

    List<EventSchedule> findByEventIdOrderByDayNumberAscSortOrderAsc(UUID eventId);

    List<EventSchedule> findByEventIdAndDayNumberOrderBySortOrderAsc(UUID eventId, Integer dayNumber);

    void deleteByEventId(UUID eventId);
}
