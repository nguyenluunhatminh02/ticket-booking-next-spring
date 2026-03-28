package com.minh.ticket_booking.booking.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CreateVenueRequest {
    @NotBlank private String name;
    private String address;
    @NotBlank private String city;
    private String state;
    @NotBlank private String country;
    private String zipCode;
    @NotNull @Positive private Integer capacity;
    private String seatMapConfig;
    private String imageUrl;
    private Double latitude;
    private Double longitude;
}
