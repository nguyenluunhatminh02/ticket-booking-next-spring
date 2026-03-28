package com.minh.ticket_booking.booking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.booking.config.MuxProperties;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Service for interacting with Mux REST API.
 * Handles: Direct Upload URL creation, Asset management, Asset status queries.
 *
 * Mux API docs: https://docs.mux.com/api-reference
 */
@Slf4j
@Service
public class MuxApiService {

    private static final String MUX_BASE_URL = "https://api.mux.com";
    private static final String UPLOADS_URL = MUX_BASE_URL + "/video/v1/uploads";
    private static final String ASSETS_URL = MUX_BASE_URL + "/video/v1/assets";

    private final MuxProperties muxProperties;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public MuxApiService(MuxProperties muxProperties) {
        this.muxProperties = muxProperties;
        this.restTemplate = new RestTemplate();
        this.objectMapper = new ObjectMapper();
    }

    /**
     * Create a Direct Upload URL for client-side video upload via @mux/upchunk.
     *
     * @return Map containing "uploadUrl" (for upchunk) and "uploadId"
     */
    @CircuitBreaker(name = "mux", fallbackMethod = "createDirectUploadFallback")
    @Retry(name = "mux")
    public Map<String, String> createDirectUpload() {
        validateApiConfig();

        try {
            Map<String, Object> newAssetSettings = new HashMap<>();
            newAssetSettings.put("playback_policy", new String[]{"signed"});
            newAssetSettings.put("encoding_tier", "baseline");

            Map<String, Object> body = new HashMap<>();
            body.put("cors_origin", "*");
            body.put("new_asset_settings", newAssetSettings);
            body.put("timeout", 3600); // 1 hour upload timeout

            HttpEntity<String> request = new HttpEntity<>(
                    objectMapper.writeValueAsString(body),
                    createHeaders()
            );

            ResponseEntity<String> response = restTemplate.exchange(
                    UPLOADS_URL, HttpMethod.POST, request, String.class
            );

            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode data = root.get("data");

            String uploadUrl = data.get("url").asText();
            String uploadId = data.get("id").asText();

            log.info("Created Mux direct upload: uploadId={}", uploadId);

            Map<String, String> result = new HashMap<>();
            result.put("uploadUrl", uploadUrl);
            result.put("uploadId", uploadId);
            return result;

        } catch (Exception e) {
            log.error("Failed to create Mux direct upload: {}", e.getMessage());
            throw new RuntimeException("Failed to create video upload URL", e);
        }
    }

    /**
     * Get asset info from an upload ID (after upload completes).
     *
     * @param uploadId The Mux upload ID
     * @return Map with "assetId", "playbackId", "status"
     */
    @CircuitBreaker(name = "mux", fallbackMethod = "getUploadAssetFallback")
    @Retry(name = "mux")
    public Map<String, String> getUploadAsset(String uploadId) {
        validateApiConfig();

        try {
            HttpEntity<Void> request = new HttpEntity<>(createHeaders());

            ResponseEntity<String> response = restTemplate.exchange(
                    UPLOADS_URL + "/" + uploadId, HttpMethod.GET, request, String.class
            );

            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode data = root.get("data");

            Map<String, String> result = new HashMap<>();
            result.put("uploadId", data.get("id").asText());
            result.put("status", data.get("status").asText());

            if (data.has("asset_id") && !data.get("asset_id").isNull()) {
                String assetId = data.get("asset_id").asText();
                result.put("assetId", assetId);

                // Get the playback ID from the asset
                Map<String, String> assetInfo = getAssetInfo(assetId);
                result.putAll(assetInfo);
            }

            return result;

        } catch (Exception e) {
            log.error("Failed to get upload info for {}: {}", uploadId, e.getMessage());
            throw new RuntimeException("Failed to get upload info", e);
        }
    }

    /**
     * Get asset details including playback ID and status.
     *
     * @param assetId Mux asset ID
     * @return Map with "assetId", "playbackId", "assetStatus", "duration"
     */
    @CircuitBreaker(name = "mux", fallbackMethod = "getAssetInfoFallback")
    @Retry(name = "mux")
    public Map<String, String> getAssetInfo(String assetId) {
        validateApiConfig();

        try {
            HttpEntity<Void> request = new HttpEntity<>(createHeaders());

            ResponseEntity<String> response = restTemplate.exchange(
                    ASSETS_URL + "/" + assetId, HttpMethod.GET, request, String.class
            );

            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode data = root.get("data");

            Map<String, String> result = new HashMap<>();
            result.put("assetId", data.get("id").asText());
            result.put("assetStatus", data.get("status").asText());

            if (data.has("duration") && !data.get("duration").isNull()) {
                result.put("duration", String.valueOf(data.get("duration").asDouble()));
            }

            // Get signed playback ID
            if (data.has("playback_ids") && data.get("playback_ids").isArray()) {
                for (JsonNode pid : data.get("playback_ids")) {
                    String policy = pid.get("policy").asText();
                    if ("signed".equals(policy) || "public".equals(policy)) {
                        result.put("playbackId", pid.get("id").asText());
                        result.put("playbackPolicy", policy);
                        break;
                    }
                }
            }

            return result;

        } catch (Exception e) {
            log.error("Failed to get asset info for {}: {}", assetId, e.getMessage());
            throw new RuntimeException("Failed to get asset info", e);
        }
    }

    /**
     * Delete a Mux asset.
     *
     * @param assetId Mux asset ID to delete
     */
    @CircuitBreaker(name = "mux", fallbackMethod = "deleteAssetFallback")
    @Retry(name = "mux")
    public void deleteAsset(String assetId) {
        validateApiConfig();

        try {
            HttpEntity<Void> request = new HttpEntity<>(createHeaders());
            restTemplate.exchange(
                    ASSETS_URL + "/" + assetId, HttpMethod.DELETE, request, String.class
            );
            log.info("Deleted Mux asset: {}", assetId);
        } catch (Exception e) {
            log.error("Failed to delete Mux asset {}: {}", assetId, e.getMessage());
            throw new RuntimeException("Failed to delete video asset", e);
        }
    }

    /**
     * Create asset from an existing URL (for linking external videos).
     *
     * @param videoUrl The URL of the video to ingest
     * @return Map with "assetId", "playbackId"
     */
    @CircuitBreaker(name = "mux", fallbackMethod = "createAssetFromUrlFallback")
    @Retry(name = "mux")
    public Map<String, String> createAssetFromUrl(String videoUrl) {
        validateApiConfig();

        try {
            Map<String, Object> input = new HashMap<>();
            input.put("url", videoUrl);

            Map<String, Object> body = new HashMap<>();
            body.put("input", new Object[]{input});
            body.put("playback_policy", new String[]{"signed"});
            body.put("encoding_tier", "baseline");

            HttpEntity<String> request = new HttpEntity<>(
                    objectMapper.writeValueAsString(body),
                    createHeaders()
            );

            ResponseEntity<String> response = restTemplate.exchange(
                    ASSETS_URL, HttpMethod.POST, request, String.class
            );

            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode data = root.get("data");

            Map<String, String> result = new HashMap<>();
            result.put("assetId", data.get("id").asText());
            result.put("assetStatus", data.get("status").asText());

            if (data.has("playback_ids") && data.get("playback_ids").isArray()) {
                for (JsonNode pid : data.get("playback_ids")) {
                    result.put("playbackId", pid.get("id").asText());
                    break;
                }
            }

            log.info("Created Mux asset from URL: assetId={}", result.get("assetId"));
            return result;

        } catch (Exception e) {
            log.error("Failed to create Mux asset from URL: {}", e.getMessage());
            throw new RuntimeException("Failed to create video asset from URL", e);
        }
    }

    public boolean isApiConfigured() {
        return muxProperties.isApiConfigured();
    }

    private HttpHeaders createHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        String auth = muxProperties.getAccessTokenId() + ":" + muxProperties.getSecretKey();
        String encodedAuth = Base64.getEncoder()
                .encodeToString(auth.getBytes(StandardCharsets.UTF_8));
        headers.set("Authorization", "Basic " + encodedAuth);

        return headers;
    }

    private void validateApiConfig() {
        if (!muxProperties.isApiConfigured()) {
            throw new IllegalStateException("Mux API credentials are not configured");
        }
    }

    // === Circuit Breaker Fallback Methods ===

    private Map<String, String> createDirectUploadFallback(Exception e) {
        log.warn("Mux circuit breaker open — createDirectUpload unavailable: {}", e.getMessage());
        throw new RuntimeException("Video upload service is temporarily unavailable. Please try again later.", e);
    }

    private Map<String, String> getUploadAssetFallback(String uploadId, Exception e) {
        log.warn("Mux circuit breaker open — getUploadAsset unavailable for {}: {}", uploadId, e.getMessage());
        throw new RuntimeException("Video service is temporarily unavailable. Please try again later.", e);
    }

    private Map<String, String> getAssetInfoFallback(String assetId, Exception e) {
        log.warn("Mux circuit breaker open — getAssetInfo unavailable for {}: {}", assetId, e.getMessage());
        throw new RuntimeException("Video service is temporarily unavailable. Please try again later.", e);
    }

    private void deleteAssetFallback(String assetId, Exception e) {
        log.warn("Mux circuit breaker open — deleteAsset unavailable for {}: {}", assetId, e.getMessage());
        throw new RuntimeException("Video service is temporarily unavailable. Please try again later.", e);
    }

    private Map<String, String> createAssetFromUrlFallback(String videoUrl, Exception e) {
        log.warn("Mux circuit breaker open — createAssetFromUrl unavailable: {}", e.getMessage());
        throw new RuntimeException("Video service is temporarily unavailable. Please try again later.", e);
    }
}
