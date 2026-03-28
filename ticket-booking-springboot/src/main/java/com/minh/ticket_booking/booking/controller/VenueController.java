package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.dto.BookingMapper;
import com.minh.ticket_booking.booking.dto.request.CreateVenueRequest;
import com.minh.ticket_booking.booking.dto.response.VenueResponse;
import com.minh.ticket_booking.booking.entity.Venue;
import com.minh.ticket_booking.booking.repository.VenueRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/venues")
@RequiredArgsConstructor
public class VenueController {

    private final VenueRepository venueRepository;

    @GetMapping
    public ResponseEntity<List<VenueResponse>> listVenues(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String country) {
        List<Venue> venues;
        if (city != null) {
            venues = venueRepository.findByCityIgnoreCase(city);
        } else if (country != null) {
            venues = venueRepository.findByCountryIgnoreCase(country);
        } else {
            venues = venueRepository.findAll();
        }
        return ResponseEntity.ok(
                venues.stream().map(BookingMapper::toVenueResponse).collect(Collectors.toList()));
    }

    @GetMapping("/{venueId}")
    public ResponseEntity<VenueResponse> getVenue(@PathVariable UUID venueId) {
        Venue venue = venueRepository.findById(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue", "id", venueId));
        return ResponseEntity.ok(BookingMapper.toVenueResponse(venue));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<VenueResponse> createVenue(@Valid @RequestBody CreateVenueRequest request) {
        Venue venue = Venue.builder()
                .name(request.getName())
                .address(request.getAddress())
                .city(request.getCity())
                .state(request.getState())
                .country(request.getCountry())
                .zipCode(request.getZipCode())
                .capacity(request.getCapacity())
                .seatMapConfig(request.getSeatMapConfig())
                .imageUrl(request.getImageUrl())
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .build();
        venue = venueRepository.save(venue);
        return ResponseEntity.status(HttpStatus.CREATED).body(BookingMapper.toVenueResponse(venue));
    }

    @PutMapping("/{venueId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<VenueResponse> updateVenue(
            @PathVariable UUID venueId,
            @Valid @RequestBody CreateVenueRequest request) {
        Venue venue = venueRepository.findById(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue", "id", venueId));

        venue.setName(request.getName());
        venue.setAddress(request.getAddress());
        venue.setCity(request.getCity());
        venue.setState(request.getState());
        venue.setCountry(request.getCountry());
        venue.setZipCode(request.getZipCode());
        venue.setCapacity(request.getCapacity());
        if (request.getSeatMapConfig() != null) venue.setSeatMapConfig(request.getSeatMapConfig());
        if (request.getImageUrl() != null) venue.setImageUrl(request.getImageUrl());
        if (request.getLatitude() != null) venue.setLatitude(request.getLatitude());
        if (request.getLongitude() != null) venue.setLongitude(request.getLongitude());

        venueRepository.save(venue);
        return ResponseEntity.ok(BookingMapper.toVenueResponse(venue));
    }

    @DeleteMapping("/{venueId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteVenue(@PathVariable UUID venueId) {
        if (!venueRepository.existsById(venueId)) {
            throw new ResourceNotFoundException("Venue", "id", venueId);
        }
        venueRepository.deleteById(venueId);
        return ResponseEntity.noContent().build();
    }
}
