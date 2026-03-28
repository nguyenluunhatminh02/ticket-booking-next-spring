package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.request.CreateOrganizerRequest;
import com.minh.ticket_booking.booking.dto.response.OrganizerResponse;
import com.minh.ticket_booking.booking.service.OrganizerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/organizers")
@RequiredArgsConstructor
public class OrganizerController {

    private final OrganizerService organizerService;

    @GetMapping
    public ResponseEntity<Page<OrganizerResponse>> listOrganizers(
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "name", direction = Sort.Direction.ASC) Pageable pageable) {
        return ResponseEntity.ok(organizerService.listOrganizers(search, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrganizerResponse> getOrganizer(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        UUID userId = principal != null ? principal.getId() : null;
        return ResponseEntity.ok(organizerService.getOrganizer(id, userId));
    }

    @PostMapping
    public ResponseEntity<OrganizerResponse> createOrganizer(
            @Valid @RequestBody CreateOrganizerRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        User user = principal.toUser();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(organizerService.createOrganizer(request, user));
    }

    @PutMapping("/{id}")
    public ResponseEntity<OrganizerResponse> updateOrganizer(
            @PathVariable UUID id,
            @Valid @RequestBody CreateOrganizerRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(organizerService.updateOrganizer(id, request, principal.getId()));
    }

    @PostMapping("/{id}/follow")
    public ResponseEntity<OrganizerResponse> followOrganizer(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        User user = principal.toUser();
        return ResponseEntity.ok(organizerService.followOrganizer(id, user));
    }

    @DeleteMapping("/{id}/follow")
    public ResponseEntity<OrganizerResponse> unfollowOrganizer(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        User user = principal.toUser();
        return ResponseEntity.ok(organizerService.unfollowOrganizer(id, user));
    }
}
