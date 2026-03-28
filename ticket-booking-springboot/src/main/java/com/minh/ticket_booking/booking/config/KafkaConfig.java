package com.minh.ticket_booking.booking.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

/**
 * Kafka topic configuration using KRaft mode (no Zookeeper).
 * Defines all event-driven topics for the ticket booking system.
 * Only active when KafkaAdmin bean is available (i.e., Kafka auto-config is enabled).
 */
@Configuration
@ConditionalOnBean(KafkaAdmin.class)
public class KafkaConfig {

    // ─── Topic Names ─────────────────────────────────────────
    public static final String TOPIC_TICKET_BOOKED = "ticket.booked";
    public static final String TOPIC_PAYMENT_COMPLETED = "ticket.payment.completed";
    public static final String TOPIC_PAYMENT_FAILED = "ticket.payment.failed";
    public static final String TOPIC_CHECKIN_COMPLETED = "ticket.checkin.completed";
    public static final String TOPIC_RESERVATION_CREATED = "ticket.reservation.created";
    public static final String TOPIC_RESERVATION_EXPIRED = "ticket.reservation.expired";
    public static final String TOPIC_USER_REGISTERED = "user.registered";
    public static final String TOPIC_NOTIFICATION = "notification.send";

    // ─── Topic Beans ─────────────────────────────────────────

    @Bean
    public NewTopic ticketBookedTopic() {
        return TopicBuilder.name(TOPIC_TICKET_BOOKED)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic paymentCompletedTopic() {
        return TopicBuilder.name(TOPIC_PAYMENT_COMPLETED)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic paymentFailedTopic() {
        return TopicBuilder.name(TOPIC_PAYMENT_FAILED)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic checkinCompletedTopic() {
        return TopicBuilder.name(TOPIC_CHECKIN_COMPLETED)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic reservationCreatedTopic() {
        return TopicBuilder.name(TOPIC_RESERVATION_CREATED)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic reservationExpiredTopic() {
        return TopicBuilder.name(TOPIC_RESERVATION_EXPIRED)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic userRegisteredTopic() {
        return TopicBuilder.name(TOPIC_USER_REGISTERED)
                .partitions(1)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic notificationTopic() {
        return TopicBuilder.name(TOPIC_NOTIFICATION)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
