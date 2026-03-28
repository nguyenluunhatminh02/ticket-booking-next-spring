package com.minh.ticket_booking.auth.controller;

import com.minh.ticket_booking.auth.dto.request.DeactivateAccountRequest;
import com.minh.ticket_booking.auth.dto.request.UpdateProfileRequest;
import com.minh.ticket_booking.auth.dto.response.ApiResponse;
import com.minh.ticket_booking.auth.dto.response.UserResponse;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.auth.repository.UserRepository;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.auth.service.AuthenticationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@Tag(name = "Users", description = "User profile management")
@SecurityRequirement(name = "Bearer Authentication")
public class UserController {

    private final UserRepository userRepository;
    private final AuthenticationService authenticationService;

    @Value("${app.upload.dir:uploads}")
    private String uploadDir;

    @Value("${app.base-url:http://localhost:8082}")
    private String baseUrl;

    private static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp");
    private static final long MAX_FILE_SIZE = 5 * 1024 * 1024; // 5MB

    @GetMapping("/me")
    @Operation(summary = "Get Current User", description = "Get profile of currently authenticated user")
    public ResponseEntity<ApiResponse<UserResponse>> getCurrentUser(
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        User user = userRepository.findByIdWithRolesAndPermissions(userPrincipal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userPrincipal.getId()));
        return ResponseEntity.ok(ApiResponse.success(mapToUserResponse(user)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Get User by ID", description = "Get user profile by ID (admin only)")
    public ResponseEntity<ApiResponse<UserResponse>> getUserById(@PathVariable java.util.UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
        return ResponseEntity.ok(ApiResponse.success(mapToUserResponse(user)));
    }

    @PutMapping("/me")
    @Operation(summary = "Update Profile", description = "Update the authenticated user's profile")
    public ResponseEntity<ApiResponse<UserResponse>> updateProfile(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @Valid @RequestBody UpdateProfileRequest request) {
        User updatedUser = authenticationService.updateProfile(userPrincipal.getId(), request);
        return ResponseEntity.ok(ApiResponse.success("Profile updated successfully", mapToUserResponse(updatedUser)));
    }

    @PostMapping("/me/deactivate")
    @Operation(summary = "Deactivate Account",
        description = "Deactivate account. Requires password. All sessions revoked.")
    public ResponseEntity<ApiResponse<Void>> deactivateAccount(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @Valid @RequestBody DeactivateAccountRequest request) {
        log.info("Account deactivation requested for user: {}", userPrincipal.getEmail());
        authenticationService.deactivateAccount(userPrincipal.getId(), request);
        return ResponseEntity.ok(ApiResponse.success("Account deactivated successfully"));
    }

    @PostMapping("/me/avatar")
    @Transactional
    @Operation(summary = "Upload Avatar", description = "Upload a profile picture (max 5MB, JPEG/PNG/GIF/WebP)")
    public ResponseEntity<ApiResponse<UserResponse>> uploadAvatar(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @RequestParam("file") MultipartFile file) {

        if (file.isEmpty()) {
            throw new IllegalArgumentException("File is empty");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("File size exceeds 5MB limit");
        }
        if (!ALLOWED_TYPES.contains(file.getContentType())) {
            throw new IllegalArgumentException("Only JPEG, PNG, GIF, and WebP images are allowed");
        }

        try {
            User user = userRepository.findByIdWithRolesAndPermissions(userPrincipal.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("User", "id", userPrincipal.getId()));

            // Create upload directory
            Path avatarDir = Paths.get(uploadDir, "avatars");
            Files.createDirectories(avatarDir);

            // Generate unique filename with safe extension from content type
            String extension = switch (file.getContentType()) {
                case "image/jpeg" -> ".jpg";
                case "image/png" -> ".png";
                case "image/gif" -> ".gif";
                case "image/webp" -> ".webp";
                default -> ".jpg";
            };
            String filename = user.getId().toString() + "_" + System.currentTimeMillis() + extension;

            // Save file (validate resolved path stays within upload directory)
            Path filePath = avatarDir.resolve(filename).normalize();
            if (!filePath.startsWith(avatarDir)) {
                throw new IllegalArgumentException("Invalid file path");
            }
            Files.copy(file.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);

            // Delete old avatar file if exists
            if (user.getProfilePicture() != null && user.getProfilePicture().contains("/uploads/avatars/")) {
                String oldFilename = user.getProfilePicture().substring(user.getProfilePicture().lastIndexOf("/") + 1);
                Path oldFile = avatarDir.resolve(oldFilename);
                Files.deleteIfExists(oldFile);
            }

            // Update user profile picture URL
            String avatarUrl = baseUrl + "/uploads/avatars/" + filename;
            user.setProfilePicture(avatarUrl);
            userRepository.save(user);

            log.info("Avatar uploaded for user {}: {}", user.getEmail(), avatarUrl);
            return ResponseEntity.ok(ApiResponse.success("Avatar uploaded successfully", mapToUserResponse(user)));
        } catch (IOException e) {
            log.error("Failed to upload avatar for user {}", userPrincipal.getId(), e);
            throw new RuntimeException("Failed to upload avatar: " + e.getMessage());
        }
    }

    @DeleteMapping("/me/avatar")
    @Transactional
    @Operation(summary = "Delete Avatar", description = "Remove the current profile picture")
    public ResponseEntity<ApiResponse<UserResponse>> deleteAvatar(
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        User user = userRepository.findByIdWithRolesAndPermissions(userPrincipal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userPrincipal.getId()));

        if (user.getProfilePicture() != null && user.getProfilePicture().contains("/uploads/avatars/")) {
            try {
                String filename = user.getProfilePicture().substring(user.getProfilePicture().lastIndexOf("/") + 1);
                Path avatarDir = Paths.get(uploadDir, "avatars");
                Files.deleteIfExists(avatarDir.resolve(filename));
            } catch (IOException e) {
                log.warn("Failed to delete avatar file for user {}", userPrincipal.getId(), e);
            }
        }

        user.setProfilePicture(null);
        userRepository.save(user);
        return ResponseEntity.ok(ApiResponse.success("Avatar removed", mapToUserResponse(user)));
    }

    private UserResponse mapToUserResponse(User user) {
        return UserResponse.builder()
                .id(user.getId().toString()).email(user.getEmail())
                .firstName(user.getFirstName()).lastName(user.getLastName())
                .phoneNumber(user.getPhoneNumber()).profilePicture(user.getProfilePicture())
                .enabled(user.isEnabled()).emailVerified(user.isEmailVerified())
                .mfaEnabled(user.isMfaEnabled())
                .roles(user.getRoles().stream().map(r -> r.getName()).collect(Collectors.toSet()))
                .createdAt(user.getCreatedAt()).updatedAt(user.getUpdatedAt())
                .lastLoginAt(user.getLastLoginAt()).build();
    }
}
