package com.minh.ticket_booking.booking.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter @Setter
@Configuration
@ConfigurationProperties(prefix = "ticket")
public class TicketProperties {

    private ReservationConfig reservation = new ReservationConfig();
    private QueueConfig queue = new QueueConfig();
    private SeatConfig seat = new SeatConfig();

    @Getter @Setter
    public static class ReservationConfig {
        private int expiryMinutes = 15;
        private int maxTicketsPerUser = 4;
        private int maxSeatsPerRequest = 10;
    }

    @Getter @Setter
    public static class QueueConfig {
        private int batchSize = 100;
        private long processIntervalMs = 5000;
        private int activeSlotDurationSeconds = 900;
        private int activationThreshold = 50;
    }

    @Getter @Setter
    public static class SeatConfig {
        private int cacheTtlMinutes = 5;
        private boolean websocketUpdateEnabled = true;
    }
}
