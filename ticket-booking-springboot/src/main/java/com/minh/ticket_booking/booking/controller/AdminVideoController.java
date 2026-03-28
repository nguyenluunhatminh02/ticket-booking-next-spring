package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.entity.Event;
import com.minh.ticket_booking.booking.entity.enums.EventMode;
import com.minh.ticket_booking.booking.repository.EventRepository;
import com.minh.ticket_booking.booking.service.MuxApiService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/**
 * Admin controller for managing event videos via Mux.
 *
 * Provides:
 * - Create a Direct Upload URL (for client-side upload via @mux/upchunk)
 * - Link uploaded video to an event (set playbackId/assetId)
 * - Add video from external URL
 * - Check upload/asset status
 * - Remove video from event
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/admin/events/{eventId}/video")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminVideoController {

    private final MuxApiService muxApiService;
    private final EventRepository eventRepository;

    /**
     * Create a Mux Direct Upload URL.
     * The frontend uses this URL with @mux/upchunk to upload video directly to Mux.
     *
     * POST /api/v1/admin/events/{eventId}/video/upload-url
     */
    @PostMapping("/upload-url")
    public ResponseEntity<?> createUploadUrl(@PathVariable UUID eventId) {

        if (!muxApiService.isApiConfigured()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "Mux API is not configured"));
        }

        // Verify event exists
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId.toString()));

        Map<String, String> upload = muxApiService.createDirectUpload();

        log.info("Created upload URL for event '{}' ({}): uploadId={}",
                event.getName(), eventId, upload.get("uploadId"));

        return ResponseEntity.ok(Map.of(
                "uploadUrl", upload.get("uploadUrl"),
                "uploadId", upload.get("uploadId"),
                "eventId", eventId.toString(),
                "eventName", event.getName()
        ));
    }

    /**
     * Check the status of an upload and link it to the event when ready.
     * Called by frontend after upload completes to get the playback ID.
     *
     * POST /api/v1/admin/events/{eventId}/video/link-upload
     * Body: { "uploadId": "..." }
     */
    @PostMapping("/link-upload")
    public ResponseEntity<?> linkUploadToEvent(
            @PathVariable UUID eventId,
            @RequestBody Map<String, String> body) {

        if (!muxApiService.isApiConfigured()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "Mux API is not configured"));
        }

        String uploadId = body.get("uploadId");
        if (uploadId == null || uploadId.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "uploadId is required"));
        }

        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId.toString()));

        // Get asset info from the upload
        Map<String, String> uploadInfo = muxApiService.getUploadAsset(uploadId);

        String status = uploadInfo.get("status");
        if (!"asset_created".equals(status) && !"ready".equals(status)) {
            return ResponseEntity.ok(Map.of(
                    "status", status,
                    "message", "Upload is still processing. Please try again later."
            ));
        }

        String assetId = uploadInfo.get("assetId");
        String playbackId = uploadInfo.get("playbackId");

        if (playbackId == null) {
            return ResponseEntity.ok(Map.of(
                    "status", "processing",
                    "assetId", assetId != null ? assetId : "",
                    "message", "Asset is still being processed. Please try again in a moment."
            ));
        }

        // Update event with Mux asset info
        event.setMuxAssetId(assetId);
        event.setMuxPlaybackId(playbackId);

        // Auto-switch to ONLINE mode if it was OFFLINE
        if (event.getEventMode() == EventMode.OFFLINE) {
            event.setEventMode(EventMode.HYBRID);
        }

        eventRepository.save(event);

        log.info("Linked Mux video to event '{}': assetId={}, playbackId={}",
                event.getName(), assetId, playbackId);

        return ResponseEntity.ok(Map.of(
                "status", "linked",
                "assetId", assetId,
                "playbackId", playbackId,
                "eventMode", event.getEventMode().name(),
                "message", "Video successfully linked to event"
        ));
    }

    /**
     * Add a video from an external URL (Mux will ingest it).
     *
     * POST /api/v1/admin/events/{eventId}/video/from-url
     * Body: { "videoUrl": "https://..." }
     */
    @PostMapping("/from-url")
    public ResponseEntity<?> addVideoFromUrl(
            @PathVariable UUID eventId,
            @RequestBody Map<String, String> body) {

        if (!muxApiService.isApiConfigured()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "Mux API is not configured"));
        }

        String videoUrl = body.get("videoUrl");
        if (videoUrl == null || videoUrl.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "videoUrl is required"));
        }

        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId.toString()));

        Map<String, String> assetInfo = muxApiService.createAssetFromUrl(videoUrl);

        event.setMuxAssetId(assetInfo.get("assetId"));
        if (assetInfo.get("playbackId") != null) {
            event.setMuxPlaybackId(assetInfo.get("playbackId"));
        }

        if (event.getEventMode() == EventMode.OFFLINE) {
            event.setEventMode(EventMode.HYBRID);
        }

        eventRepository.save(event);

        log.info("Added video from URL to event '{}': assetId={}", event.getName(), assetInfo.get("assetId"));

        return ResponseEntity.ok(Map.of(
                "assetId", assetInfo.get("assetId"),
                "playbackId", assetInfo.getOrDefault("playbackId", ""),
                "assetStatus", assetInfo.get("assetStatus"),
                "eventMode", event.getEventMode().name(),
                "message", "Video is being processed by Mux"
        ));
    }

    /**
     * Set event playback ID manually (for events that already have a Mux asset).
     *
     * PUT /api/v1/admin/events/{eventId}/video
     * Body: { "playbackId": "...", "assetId": "...", "eventMode": "ONLINE" }
     */
    @PutMapping
    public ResponseEntity<?> updateVideoSettings(
            @PathVariable UUID eventId,
            @RequestBody Map<String, String> body) {

        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId.toString()));

        if (body.containsKey("playbackId")) {
            event.setMuxPlaybackId(body.get("playbackId"));
        }
        if (body.containsKey("assetId")) {
            event.setMuxAssetId(body.get("assetId"));
        }
        if (body.containsKey("eventMode")) {
            event.setEventMode(EventMode.valueOf(body.get("eventMode")));
        }

        eventRepository.save(event);

        log.info("Updated video settings for event '{}': playbackId={}, mode={}",
                event.getName(), event.getMuxPlaybackId(), event.getEventMode());

        return ResponseEntity.ok(Map.of(
                "eventId", eventId.toString(),
                "playbackId", event.getMuxPlaybackId() != null ? event.getMuxPlaybackId() : "",
                "assetId", event.getMuxAssetId() != null ? event.getMuxAssetId() : "",
                "eventMode", event.getEventMode().name(),
                "message", "Video settings updated"
        ));
    }

    /**
     * Get the current video/asset status for an event.
     *
     * GET /api/v1/admin/events/{eventId}/video/status
     */
    @GetMapping("/status")
    public ResponseEntity<?> getVideoStatus(@PathVariable UUID eventId) {

        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId.toString()));

        String assetId = event.getMuxAssetId();
        String playbackId = event.getMuxPlaybackId();

        if (assetId == null && playbackId == null) {
            return ResponseEntity.ok(Map.of(
                    "eventId", eventId.toString(),
                    "hasVideo", false,
                    "eventMode", event.getEventMode().name()
            ));
        }

        // If we have an assetId and API is configured, get live status from Mux
        if (assetId != null && muxApiService.isApiConfigured()) {
            try {
                Map<String, String> assetInfo = muxApiService.getAssetInfo(assetId);
                return ResponseEntity.ok(Map.of(
                        "eventId", eventId.toString(),
                        "hasVideo", true,
                        "assetId", assetId,
                        "playbackId", playbackId != null ? playbackId : assetInfo.getOrDefault("playbackId", ""),
                        "assetStatus", assetInfo.getOrDefault("assetStatus", "unknown"),
                        "duration", assetInfo.getOrDefault("duration", ""),
                        "eventMode", event.getEventMode().name()
                ));
            } catch (Exception e) {
                log.warn("Could not get Mux asset status for {}: {}", assetId, e.getMessage());
            }
        }

        return ResponseEntity.ok(Map.of(
                "eventId", eventId.toString(),
                "hasVideo", true,
                "assetId", assetId != null ? assetId : "",
                "playbackId", playbackId != null ? playbackId : "",
                "eventMode", event.getEventMode().name()
        ));
    }

    /**
     * Remove video from an event (optionally delete from Mux too).
     *
     * DELETE /api/v1/admin/events/{eventId}/video?deleteMuxAsset=true
     */
    @DeleteMapping
    public ResponseEntity<?> removeVideo(
            @PathVariable UUID eventId,
            @RequestParam(defaultValue = "false") boolean deleteMuxAsset) {

        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId.toString()));

        String assetId = event.getMuxAssetId();

        // Delete from Mux if requested
        if (deleteMuxAsset && assetId != null && muxApiService.isApiConfigured()) {
            try {
                muxApiService.deleteAsset(assetId);
            } catch (Exception e) {
                log.warn("Failed to delete Mux asset {}: {}", assetId, e.getMessage());
            }
        }

        event.setMuxPlaybackId(null);
        event.setMuxAssetId(null);
        eventRepository.save(event);

        log.info("Removed video from event '{}' (deleteMux={})", event.getName(), deleteMuxAsset);

        return ResponseEntity.ok(Map.of(
                "eventId", eventId.toString(),
                "message", "Video removed from event"
        ));
    }
}
