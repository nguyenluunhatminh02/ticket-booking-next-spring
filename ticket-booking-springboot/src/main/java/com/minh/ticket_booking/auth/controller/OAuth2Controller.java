package com.minh.ticket_booking.auth.controller;

import com.minh.ticket_booking.auth.dto.response.ApiResponse;
import com.minh.ticket_booking.auth.entity.OAuthAccount;
import com.minh.ticket_booking.auth.repository.OAuthAccountRepository;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.auth.service.AuditLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/v1/auth/oauth2")
@RequiredArgsConstructor
@Tag(name = "OAuth2", description = "OAuth2 social login management")
public class OAuth2Controller {

    private final OAuthAccountRepository oAuthAccountRepository;
    private final AuditLogService auditLogService;

    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrl;

    @GetMapping("/providers")
    @Operation(summary = "Get OAuth2 Providers", description = "List available OAuth2 login providers with authorization URLs")
    public ResponseEntity<ApiResponse<List<Map<String, String>>>> getProviders() {
        List<Map<String, String>> providers = List.of(
                Map.of("name", "google", "displayName", "Google",
                        "authUrl", baseUrl + "/oauth2/authorize/google",
                        "icon", "google"),
                Map.of("name", "github", "displayName", "GitHub",
                        "authUrl", baseUrl + "/oauth2/authorize/github",
                        "icon", "github"),
                Map.of("name", "microsoft", "displayName", "Microsoft",
                        "authUrl", baseUrl + "/oauth2/authorize/microsoft",
                        "icon", "microsoft")
        );
        return ResponseEntity.ok(ApiResponse.success(providers));
    }

    @GetMapping("/connected-accounts")
    @Operation(summary = "Get Connected OAuth2 Accounts",
            description = "List all OAuth2 accounts linked to the current user",
            security = @SecurityRequirement(name = "Bearer Authentication"))
    public ResponseEntity<ApiResponse<List<ConnectedAccountResponse>>> getConnectedAccounts(
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        List<OAuthAccount> accounts = oAuthAccountRepository.findByUserId(userPrincipal.getId());
        List<ConnectedAccountResponse> response = accounts.stream()
                .map(a -> new ConnectedAccountResponse(
                        a.getId().toString(), a.getProvider(), a.getEmail(),
                        a.getName(), a.getImageUrl(), a.getCreatedAt().toString()))
                .toList();
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @DeleteMapping("/connected-accounts/{provider}")
    @Operation(summary = "Disconnect OAuth2 Account",
            description = "Remove a linked OAuth2 account from the current user",
            security = @SecurityRequirement(name = "Bearer Authentication"))
    public ResponseEntity<ApiResponse<Void>> disconnectAccount(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @PathVariable String provider) {
        List<OAuthAccount> accounts = oAuthAccountRepository.findByUserId(userPrincipal.getId());
        OAuthAccount account = accounts.stream()
                .filter(a -> a.getProvider().equalsIgnoreCase(provider))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("OAuth account not found for provider: " + provider));

        // Prevent disconnecting if it's the only auth method (no password set)
        if (accounts.size() <= 1 && account.getUser().getPasswordHash() == null) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Cannot disconnect the only authentication method. Set a password first."));
        }

        oAuthAccountRepository.delete(account);
        auditLogService.log(userPrincipal.getId(), "OAUTH_UNLINKED",
                "OAuth account unlinked: " + provider, null);
        return ResponseEntity.ok(ApiResponse.success("OAuth account disconnected successfully"));
    }

    // DTO record for connected account response
    public record ConnectedAccountResponse(
            String id, String provider, String email,
            String name, String imageUrl, String connectedAt) {}
}
