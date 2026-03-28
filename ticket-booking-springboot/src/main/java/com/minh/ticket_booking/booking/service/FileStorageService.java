package com.minh.ticket_booking.booking.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;

/**
 * Service for storing uploaded files (images and videos) on the local filesystem.
 * Files are organized under {upload.dir}/events/{eventId}/
 */
@Slf4j
@Service
public class FileStorageService {

    private static final Set<String> ALLOWED_IMAGE_TYPES = Set.of(
            "image/jpeg", "image/png", "image/gif", "image/webp", "image/svg+xml"
    );

    private static final Set<String> ALLOWED_VIDEO_TYPES = Set.of(
            "video/mp4", "video/webm", "video/quicktime", "video/x-msvideo", "video/x-matroska"
    );

    private static final Set<String> ALLOWED_IMAGE_EXTENSIONS = Set.of(
            ".jpg", ".jpeg", ".png", ".gif", ".webp", ".svg"
    );

    private static final Set<String> ALLOWED_VIDEO_EXTENSIONS = Set.of(
            ".mp4", ".webm", ".mov", ".avi", ".mkv"
    );

    private static final long MAX_IMAGE_SIZE = 10 * 1024 * 1024; // 10MB
    private static final long MAX_VIDEO_SIZE = 100 * 1024 * 1024; // 100MB

    private final Path uploadDir;

    public FileStorageService(@Value("${app.upload.dir:uploads}") String uploadDir) {
        this.uploadDir = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.uploadDir);
        } catch (IOException e) {
            throw new RuntimeException("Could not create upload directory: " + this.uploadDir, e);
        }
    }

    /**
     * Store an image file for an event. Returns the relative path from upload root.
     */
    public String storeImage(UUID eventId, MultipartFile file) {
        validateFile(file, ALLOWED_IMAGE_TYPES, ALLOWED_IMAGE_EXTENSIONS, MAX_IMAGE_SIZE, "image");
        return storeFile(eventId, file, "images");
    }

    /**
     * Store a video file for an event. Returns the relative path from upload root.
     */
    public String storeVideo(UUID eventId, MultipartFile file) {
        validateFile(file, ALLOWED_VIDEO_TYPES, ALLOWED_VIDEO_EXTENSIONS, MAX_VIDEO_SIZE, "video");
        return storeFile(eventId, file, "videos");
    }

    /**
     * Delete a file by its relative path.
     */
    public boolean deleteFile(String relativePath) {
        try {
            Path filePath = uploadDir.resolve(relativePath).normalize();
            // Use toRealPath() to resolve symlinks and prevent symlink-based path traversal
            if (Files.exists(filePath) && !filePath.toRealPath().startsWith(uploadDir.toRealPath())) {
                log.warn("Attempted path traversal: {}", relativePath);
                return false;
            }
            if (!filePath.startsWith(uploadDir)) {
                log.warn("Attempted path traversal: {}", relativePath);
                return false;
            }
            return Files.deleteIfExists(filePath);
        } catch (IOException e) {
            log.error("Failed to delete file: {}", relativePath, e);
            return false;
        }
    }

    /**
     * Get the absolute path for a relative file path.
     */
    public Path resolveFile(String relativePath) {
        return uploadDir.resolve(relativePath).normalize();
    }

    private String storeFile(UUID eventId, MultipartFile file, String subDir) {
        String originalFilename = file.getOriginalFilename();
        String extension = getExtension(originalFilename);
        String uniqueName = UUID.randomUUID() + extension;

        Path targetDir = uploadDir.resolve("events").resolve(eventId.toString()).resolve(subDir);
        try {
            Files.createDirectories(targetDir);
            Path targetPath = targetDir.resolve(uniqueName);
            Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);

            // Return relative path from upload root
            String relativePath = uploadDir.relativize(targetPath).toString().replace("\\", "/");
            log.info("Stored {} file for event {}: {}", subDir, eventId, relativePath);
            return relativePath;
        } catch (IOException e) {
            throw new RuntimeException("Failed to store file: " + originalFilename, e);
        }
    }

    private void validateFile(MultipartFile file, Set<String> allowedTypes, Set<String> allowedExtensions, long maxSize, String type) {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("File is empty");
        }
        String contentType = file.getContentType();
        if (contentType == null || !allowedTypes.contains(contentType)) {
            throw new IllegalArgumentException(
                    "Invalid " + type + " type: " + contentType + ". Allowed: " + allowedTypes);
        }
        // Also validate file extension to prevent MIME type spoofing
        String extension = getExtension(file.getOriginalFilename()).toLowerCase();
        if (!allowedExtensions.contains(extension)) {
            throw new IllegalArgumentException(
                    "Invalid " + type + " file extension: " + extension + ". Allowed: " + allowedExtensions);
        }
        if (file.getSize() > maxSize) {
            throw new IllegalArgumentException(
                    type + " file too large: " + file.getSize() + " bytes. Max: " + maxSize + " bytes");
        }
    }

    private String getExtension(String filename) {
        if (filename == null) return "";
        int dotIndex = filename.lastIndexOf('.');
        return dotIndex >= 0 ? filename.substring(dotIndex) : "";
    }
}
