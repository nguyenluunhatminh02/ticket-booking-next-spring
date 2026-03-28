package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.request.CreateCommentRequest;
import com.minh.ticket_booking.booking.dto.response.CommentResponse;
import com.minh.ticket_booking.booking.service.CommentService;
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

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/events/{eventId}/comments")
@RequiredArgsConstructor
public class CommentController {

    private final CommentService commentService;

    @GetMapping
    public ResponseEntity<Page<CommentResponse>> getComments(
            @PathVariable UUID eventId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(commentService.getCommentsByEvent(eventId, pageable));
    }

    @GetMapping("/rating")
    public ResponseEntity<Map<String, Object>> getAverageRating(@PathVariable UUID eventId) {
        Double rating = commentService.getAverageRating(eventId);
        return ResponseEntity.ok(Map.of("averageRating", rating != null ? rating : 0.0));
    }

    @GetMapping("/eligibility")
    public ResponseEntity<Map<String, Object>> checkCommentEligibility(
            @PathVariable UUID eventId,
            @AuthenticationPrincipal UserPrincipal principal) {
        boolean canComment = principal != null && commentService.canUserComment(eventId, principal.getId());
        return ResponseEntity.ok(Map.of("canComment", canComment));
    }

    @PostMapping
    public ResponseEntity<CommentResponse> createComment(
            @PathVariable UUID eventId,
            @Valid @RequestBody CreateCommentRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        User user = principal.toUser();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(commentService.createComment(eventId, request, user));
    }

    @PutMapping("/{commentId}")
    public ResponseEntity<CommentResponse> updateComment(
            @PathVariable UUID eventId,
            @PathVariable UUID commentId,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(
                commentService.updateComment(commentId, body.get("content"), principal.getId()));
    }

    @DeleteMapping("/{commentId}")
    public ResponseEntity<Void> deleteComment(
            @PathVariable UUID eventId,
            @PathVariable UUID commentId,
            @AuthenticationPrincipal UserPrincipal principal) {
        commentService.deleteComment(commentId, principal.getId());
        return ResponseEntity.noContent().build();
    }
}
