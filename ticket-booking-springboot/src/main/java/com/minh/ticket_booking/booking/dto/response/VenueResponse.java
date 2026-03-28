package com.minh.ticket_booking.booking.dto.response;

import lombok.*;

import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class VenueResponse {
    private UUID id;
    private String name;
    private String address;
    private String city;
    private String state;
    private String country;
    private String zipCode;
    private Integer capacity;
    private String imageUrl;
    private Double latitude;
    private Double longitude;
}
