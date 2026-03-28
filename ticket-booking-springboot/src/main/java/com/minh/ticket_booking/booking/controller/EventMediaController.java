package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.booking.dto.response.EventMediaResponse;
import com.minh.ticket_booking.booking.entity.EventMedia;
import com.minh.ticket_booking.booking.service.EventMediaService;
import com.minh.ticket_booking.booking.service.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.MalformedURLException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Controller for event media gallery management.
 * 
 * Public endpoints:
 *   GET /api/v1/events/{eventId}/media          - List all media for an event
 *   GET /api/v1/events/media/files/**            - Serve media files
 * 
 * Admin endpoints:
 *   POST /api/v1/events/{eventId}/media/images   - Upload multiple images
 *   POST /api/v1/events/{eventId}/media/videos   - Upload a video
 *   PUT  /api/v1/events/{eventId}/media/{id}     - Update caption
 *   DELETE /api/v1/events/{eventId}/media/{id}   - Delete media
 *   PUT  /api/v1/events/{eventId}/media/reorder  - Reorder media
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/events")
@RequiredArgsConstructor
public class EventMediaController {

    private final EventMediaService mediaService;
    private final FileStorageService fileStorageService;

    @Value("${app.base-url:http://localhost:8082}")
    private String baseUrl;

    /**
     * List all media for an event (public).
     */
    @GetMapping("/{eventId}/media")
    public ResponseEntity<List<EventMediaResponse>> getEventMedia(
            @PathVariable UUID eventId,
            @RequestParam(required = false) String type) {

        List<EventMedia> media;
        if (type != null) {
            media = mediaService.getEventMediaByType(eventId,
                    com.minh.ticket_booking.booking.entity.enums.MediaType.valueOf(type.toUpperCase()));
        } else {
            media = mediaService.getEventMedia(eventId);
        }

        List<EventMediaResponse> response = media.stream()
                .map(this::toResponse)
                .toList();

        return ResponseEntity.ok(response);
    }

    /**
     * Upload multiple images for an event (admin only).
     */
    @PostMapping("/{eventId}/media/images")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<EventMediaResponse>> uploadImages(
            @PathVariable UUID eventId,
            @RequestParam("files") List<MultipartFile> files) {

        List<EventMedia> uploaded = mediaService.uploadImages(eventId, files);
        List<EventMediaResponse> response = uploaded.stream()
                .map(this::toResponse)
                .toList();

        return ResponseEntity.ok(response);
    }

    /**
     * Upload a gallery video for an event (admin only).
     */
    @PostMapping("/{eventId}/media/videos")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EventMediaResponse> uploadVideo(
            @PathVariable UUID eventId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "caption", required = false) String caption) {

        EventMedia uploaded = mediaService.uploadVideo(eventId, file, caption);
        return ResponseEntity.ok(toResponse(uploaded));
    }

    /**
     * Update a media item's caption (admin only).
     */
    @PutMapping("/{eventId}/media/{mediaId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EventMediaResponse> updateCaption(
            @PathVariable UUID eventId,
            @PathVariable UUID mediaId,
            @RequestBody Map<String, String> body) {

        EventMedia updated = mediaService.updateCaption(mediaId, body.get("caption"));
        return ResponseEntity.ok(toResponse(updated));
    }

    /**
     * Delete a media item (admin only).
     */
    @DeleteMapping("/{eventId}/media/{mediaId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteMedia(
            @PathVariable UUID eventId,
            @PathVariable UUID mediaId) {

        mediaService.deleteMedia(mediaId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Reorder media items (admin only).
     */
    @PutMapping("/{eventId}/media/reorder")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<EventMediaResponse>> reorderMedia(
            @PathVariable UUID eventId,
            @RequestBody List<UUID> mediaIds) {

        List<EventMedia> reordered = mediaService.reorderMedia(eventId, mediaIds);
        List<EventMediaResponse> response = reordered.stream()
                .map(this::toResponse)
                .toList();
        return ResponseEntity.ok(response);
    }

    /**
     * Serve media files (public).
     */
    @GetMapping("/media/files/{*filePath}")
    public ResponseEntity<Resource> serveFile(@PathVariable String filePath) {
        // Defense-in-depth: reject path traversal attempts at controller level
        if (filePath.contains("..") || filePath.contains("~") || filePath.contains("\0")) {
            return ResponseEntity.badRequest().build();
        }
        try {
            Path file = fileStorageService.resolveFile(filePath);
            Resource resource = new UrlResource(file.toUri());

            if (!resource.exists() || !resource.isReadable()) {
                return ResponseEntity.notFound().build();
            }

            String contentType = determineContentType(filePath);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE, contentType)
                    .header(HttpHeaders.CACHE_CONTROL, "public, max-age=86400")
                    .body(resource);
        } catch (MalformedURLException e) {
            return ResponseEntity.notFound().build();
        }
    }

    private EventMediaResponse toResponse(EventMedia media) {
        String fileUrl = baseUrl + "/api/v1/events/media/files/" + media.getFilePath();
        return EventMediaResponse.builder()
                .id(media.getId())
                .eventId(media.getEvent().getId())
                .mediaType(media.getMediaType())
                .filePath(media.getFilePath())
                .fileName(media.getFileName())
                .fileSize(media.getFileSize())
                .contentType(media.getContentType())
                .caption(media.getCaption())
                .sortOrder(media.getSortOrder())
                .url(fileUrl)
                .createdAt(media.getCreatedAt())
                .build();
    }

    private String determineContentType(String filePath) {
        String lower = filePath.toLowerCase();
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".webm")) return "video/webm";
        if (lower.endsWith(".mov")) return "video/quicktime";
        return "application/octet-stream";
    }
}
