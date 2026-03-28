package com.minh.ticket_booking.booking.entity;

import com.minh.ticket_booking.booking.entity.enums.MediaType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "event_media")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EventMedia {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MediaType mediaType;

    @Column(nullable = false, length = 1000)
    private String filePath;

    @Column(nullable = false, length = 500)
    private String fileName;

    private Long fileSize;

    @Column(length = 100)
    private String contentType;

    @Column(length = 500)
    private String caption;

    @Column(nullable = false)
    @Builder.Default
    private Integer sortOrder = 0;

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;
}
