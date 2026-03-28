package com.minh.ticket_booking.booking.dto;

import com.minh.ticket_booking.booking.dto.response.*;
import com.minh.ticket_booking.booking.entity.*;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class BookingMapper {

    private BookingMapper() {}

    public static VenueResponse toVenueResponse(Venue venue) {
        return VenueResponse.builder()
                .id(venue.getId())
                .name(venue.getName())
                .address(venue.getAddress())
                .city(venue.getCity())
                .state(venue.getState())
                .country(venue.getCountry())
                .zipCode(venue.getZipCode())
                .capacity(venue.getCapacity())
                .imageUrl(venue.getImageUrl())
                .latitude(venue.getLatitude())
                .longitude(venue.getLongitude())
                .build();
    }

    public static EventResponse toEventResponse(Event event) {
        EventResponse.EventResponseBuilder builder = EventResponse.builder()
                .id(event.getId())
                .name(event.getName())
                .description(event.getDescription())
                .artistName(event.getArtistName())
                .category(event.getCategory())
                .status(event.getStatus())
                .eventMode(event.getEventMode())
                .streamingUrl(event.getStreamingUrl())
                .muxPlaybackId(event.getMuxPlaybackId())
                .bannerUrl(event.getBannerUrl())
                .eventDate(event.getEventDate())
                .endDate(event.getEndDate())
                .doorsOpenAt(event.getDoorsOpenAt())
                .coverImageUrl(event.getCoverImageUrl())
                .totalTickets(event.getTotalTickets())
                .availableTickets(event.getAvailableTickets())
                .onSaleAt(event.getOnSaleAt())
                .presaleAt(event.getPresaleAt())
                .maxTicketsPerUser(event.getMaxTicketsPerUser())
                .queueEnabled(event.getQueueEnabled())
                .createdAt(event.getCreatedAt())
                .updatedAt(event.getUpdatedAt());

        if (event.getVenue() != null) {
            builder.venue(toVenueResponse(event.getVenue()));
        }
        if (event.getTicketTiers() != null && !event.getTicketTiers().isEmpty()) {
            builder.ticketTiers(event.getTicketTiers().stream()
                    .map(BookingMapper::toTicketTierResponse)
                    .collect(Collectors.toList()));
        }
        if (event.getOrganizer() != null) {
            builder.organizer(toOrganizerResponse(event.getOrganizer(), false));
        }
        if (event.getSchedules() != null && !event.getSchedules().isEmpty()) {
            builder.schedules(event.getSchedules().stream()
                    .map(BookingMapper::toEventScheduleResponse)
                    .collect(Collectors.toList()));
        }
        return builder.build();
    }

    public static TicketTierResponse toTicketTierResponse(TicketTier tier) {
        return TicketTierResponse.builder()
                .id(tier.getId())
                .name(tier.getName())
                .description(tier.getDescription())
                .price(tier.getPrice())
                .effectivePrice(tier.getEffectivePrice())
                .currency(tier.getCurrency())
                .totalQuantity(tier.getTotalQuantity())
                .availableQuantity(tier.getAvailableQuantity())
                .maxPerUser(tier.getMaxPerUser())
                .sortOrder(tier.getSortOrder())
                .pricingPhase(tier.getPricingPhase())
                .earlyBirdPrice(tier.getEarlyBirdPrice())
                .lastMinutePrice(tier.getLastMinutePrice())
                .earlyBirdEndDate(tier.getEarlyBirdEndDate())
                .lastMinuteStartDate(tier.getLastMinuteStartDate())
                .tierType(tier.getTierType())
                .zoneName(tier.getZoneName())
                .zoneCapacity(tier.getZoneCapacity())
                .groupMinQuantity(tier.getGroupMinQuantity())
                .groupDiscountPercent(tier.getGroupDiscountPercent())
                .build();
    }

    public static SeatResponse toSeatResponse(Seat seat) {
        return SeatResponse.builder()
                .id(seat.getId())
                .section(seat.getSection())
                .rowName(seat.getRowName())
                .seatNumber(String.valueOf(seat.getSeatNumber()))
                .status(seat.getStatus())
                .price(seat.getEffectivePrice())
                .seatLabel(seat.getSeatLabel())
                .tierId(seat.getTier() != null ? seat.getTier().getId() : null)
                .tierName(seat.getTier() != null ? seat.getTier().getName() : null)
                .build();
    }

    public static SeatMapResponse toSeatMapResponse(Event event, List<Seat> seats) {
        Map<String, List<SeatResponse>> sections = seats.stream()
                .map(BookingMapper::toSeatResponse)
                .collect(Collectors.groupingBy(SeatResponse::getSection));

        long available = seats.stream()
                .filter(s -> s.getStatus() == com.minh.ticket_booking.booking.entity.enums.SeatStatus.AVAILABLE)
                .count();

        return SeatMapResponse.builder()
                .eventId(event.getId())
                .eventName(event.getName())
                .sections(sections)
                .totalSeats(seats.size())
                .availableSeats((int) available)
                .build();
    }

    public static ReservationResponse toReservationResponse(Reservation reservation) {
        ReservationResponse.ReservationResponseBuilder builder = ReservationResponse.builder()
                .id(reservation.getId())
                .eventId(reservation.getEvent().getId())
                .eventName(reservation.getEvent().getName())
                .status(reservation.getStatus())
                .totalAmount(reservation.getTotalAmount())
                .discountAmount(reservation.getDiscountAmount())
                .finalAmount(reservation.getFinalAmount())
                .couponCode(reservation.getCoupon() != null ? reservation.getCoupon().getCode() : null)
                .currency(reservation.getCurrency())
                .ticketCount(reservation.getTicketCount())
                .expiresAt(reservation.getExpiresAt())
                .confirmedAt(reservation.getConfirmedAt())
                .cancelledAt(reservation.getCancelledAt())
                .createdAt(reservation.getCreatedAt());

        if (reservation.getItems() != null && !reservation.getItems().isEmpty()) {
            builder.items(reservation.getItems().stream()
                    .map(BookingMapper::toReservationItemResponse)
                    .collect(Collectors.toList()));
        }
        return builder.build();
    }

    public static ReservationItemResponse toReservationItemResponse(ReservationItem item) {
        ReservationItemResponse.ReservationItemResponseBuilder builder = ReservationItemResponse.builder()
                .id(item.getId())
                .tierName(item.getTier() != null ? item.getTier().getName() : null)
                .priceAtBooking(item.getPriceAtBooking());

        if (item.getSeat() != null) {
            builder.section(item.getSeat().getSection())
                    .rowName(item.getSeat().getRowName())
                    .seatNumber(String.valueOf(item.getSeat().getSeatNumber()))
                    .seatLabel(item.getSeat().getSeatLabel());
        }
        return builder.build();
    }

    public static PaymentResponse toPaymentResponse(Payment payment) {
        return PaymentResponse.builder()
                .id(payment.getId())
                .reservationId(payment.getReservation().getId())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .provider(payment.getProvider())
                .status(payment.getStatus())
                .clientSecret(payment.getProviderClientSecret())
                .completedAt(payment.getCompletedAt())
                .createdAt(payment.getCreatedAt())
                .build();
    }

    public static QueuePositionResponse toQueuePositionResponse(QueueEntry entry, int totalInQueue) {
        Integer estimatedWait = null;
        if (entry.getPosition() != null) {
            estimatedWait = Math.max(1, entry.getPosition() / 10);
        }
        return QueuePositionResponse.builder()
                .id(entry.getId())
                .eventId(entry.getEvent().getId())
                .eventName(entry.getEvent().getName())
                .queueToken(entry.getQueueToken())
                .position(entry.getPosition())
                .totalInQueue(totalInQueue)
                .status(entry.getStatus())
                .estimatedWaitMinutes(estimatedWait)
                .activatedAt(entry.getActivatedAt())
                .expiresAt(entry.getExpiresAt())
                .joinedAt(entry.getJoinedAt())
                .build();
    }

    // === NEW MAPPERS ===

    public static TicketResponse toTicketResponse(Ticket ticket) {
        TicketResponse.TicketResponseBuilder builder = TicketResponse.builder()
                .id(ticket.getId())
                .ticketCode(ticket.getTicketCode())
                .tierName(ticket.getTierName())
                .seatLabel(ticket.getSeatLabel())
                .price(ticket.getPrice())
                .currency(ticket.getCurrency())
                .status(ticket.getStatus())
                .qrCodeData(ticket.getQrCodeData())
                .issuedAt(ticket.getIssuedAt())
                .usedAt(ticket.getUsedAt())
                .expiresAt(ticket.getExpiresAt());

        if (ticket.getEvent() != null) {
            builder.eventId(ticket.getEvent().getId())
                    .eventName(ticket.getEvent().getName())
                    .eventCoverImageUrl(ticket.getEvent().getCoverImageUrl())
                    .eventDate(ticket.getEvent().getEventDate());
            if (ticket.getEvent().getVenue() != null) {
                builder.venueName(ticket.getEvent().getVenue().getName())
                        .venueAddress(ticket.getEvent().getVenue().getAddress());
            }
            builder.eventMode(ticket.getEvent().getEventMode() != null
                    ? ticket.getEvent().getEventMode().name() : null);
            builder.hasLivestream(ticket.getEvent().getMuxPlaybackId() != null
                    && !ticket.getEvent().getMuxPlaybackId().isEmpty());
        }
        return builder.build();
    }

    public static CheckInResponse toCheckInResponse(CheckIn checkIn) {
        CheckInResponse.CheckInResponseBuilder builder = CheckInResponse.builder()
                .id(checkIn.getId())
                .successful(checkIn.getSuccessful())
                .failureReason(checkIn.getFailureReason())
                .checkedInAt(checkIn.getCheckedInAt());

        if (checkIn.getTicket() != null) {
            builder.ticketCode(checkIn.getTicket().getTicketCode())
                    .tierName(checkIn.getTicket().getTierName())
                    .seatLabel(checkIn.getTicket().getSeatLabel());
            if (checkIn.getTicket().getUser() != null) {
                builder.attendeeName(checkIn.getTicket().getUser().getFirstName() + " " + checkIn.getTicket().getUser().getLastName())
                        .attendeeEmail(checkIn.getTicket().getUser().getEmail());
            }
        }
        if (checkIn.getEvent() != null) {
            builder.eventName(checkIn.getEvent().getName());
        }
        return builder.build();
    }

    public static CommentResponse toCommentResponse(Comment comment) {
        CommentResponse.CommentResponseBuilder builder = CommentResponse.builder()
                .id(comment.getId())
                .content(comment.getContent())
                .rating(comment.getRating())
                .badgeType(comment.getBadgeType())
                .badgeLabel(comment.getBadgeLabel())
                .edited(comment.getEdited())
                .createdAt(comment.getCreatedAt())
                .updatedAt(comment.getUpdatedAt());

        if (comment.getUser() != null) {
            builder.userId(comment.getUser().getId())
                    .userName(comment.getUser().getFirstName() + " " + comment.getUser().getLastName());
        }

        if (comment.getReplies() != null && !comment.getReplies().isEmpty()) {
            builder.replies(comment.getReplies().stream()
                    .map(BookingMapper::toCommentResponse)
                    .collect(Collectors.toList()));
        } else {
            builder.replies(Collections.emptyList());
        }
        return builder.build();
    }

    public static EventScheduleResponse toEventScheduleResponse(EventSchedule schedule) {
        return EventScheduleResponse.builder()
                .id(schedule.getId())
                .title(schedule.getTitle())
                .description(schedule.getDescription())
                .performer(schedule.getPerformer())
                .dayNumber(schedule.getDayNumber())
                .startTime(schedule.getStartTime())
                .endTime(schedule.getEndTime())
                .sortOrder(schedule.getSortOrder())
                .build();
    }

    public static OrganizerResponse toOrganizerResponse(Organizer organizer, boolean following) {
        return OrganizerResponse.builder()
                .id(organizer.getId())
                .userId(organizer.getUser() != null ? organizer.getUser().getId() : null)
                .name(organizer.getName())
                .description(organizer.getDescription())
                .logoUrl(organizer.getLogoUrl())
                .website(organizer.getWebsite())
                .contactEmail(organizer.getContactEmail())
                .contactPhone(organizer.getContactPhone())
                .followerCount(organizer.getFollowerCount().longValue())
                .verified(organizer.getVerified())
                .following(following)
                .build();
    }

    public static ResaleListingResponse toResaleListingResponse(ResaleListing listing) {
        Event event = listing.getEvent();
        Ticket ticket = listing.getOriginalTicket();
        return ResaleListingResponse.builder()
                .id(listing.getId())
                .eventId(event.getId())
                .eventName(event.getName())
                .eventCoverImageUrl(event.getCoverImageUrl())
                .eventDate(event.getEventDate())
                .venueName(event.getVenue() != null ? event.getVenue().getName() : null)
                .tierName(ticket.getTierName())
                .seatLabel(ticket.getSeatLabel())
                .askingPrice(listing.getAskingPrice())
                .originalPrice(listing.getOriginalPrice())
                .currency(listing.getCurrency())
                .platformFeePercent(listing.getPlatformFeePercent())
                .platformFeeAmount(listing.getPlatformFeeAmount())
                .sellerPayout(listing.getSellerPayout())
                .sellerId(listing.getSeller().getId())
                .sellerName(listing.getSeller().getFirstName())
                .buyerId(listing.getBuyer() != null ? listing.getBuyer().getId() : null)
                .status(listing.getStatus())
                .lockExpiresAt(listing.getLockExpiresAt())
                .soldAt(listing.getSoldAt())
                .createdAt(listing.getCreatedAt())
                .newTicketCode(listing.getNewTicket() != null ? listing.getNewTicket().getTicketCode() : null)
                .build();
    }
}
