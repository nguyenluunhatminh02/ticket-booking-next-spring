package com.minh.ticket_booking.booking.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CreateOrganizerRequest {
    @NotBlank(message = "Organizer name is required")
    @Size(max = 200, message = "Name must be less than 200 characters")
    private String name;

    @Size(max = 2000, message = "Description must be less than 2000 characters")
    private String description;

    private String logoUrl;
    private String website;
    private String contactEmail;
    private String contactPhone;
}
