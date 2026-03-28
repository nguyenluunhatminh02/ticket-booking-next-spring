package com.minh.ticket_booking.auth.security;

import com.minh.ticket_booking.auth.config.properties.JwtProperties;
import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

import javax.crypto.SecretKey;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Component
public class JwtTokenProvider {

    private final JwtProperties jwtProperties;
    private final SecretKey secretKey;
    private final PrivateKey privateKey;
    private final PublicKey publicKey;
    private final boolean useAsymmetricKeys;

    // --- KHÔNG ĐƯỢC ĐỂ CONSTRUCTOR RỖNG (NO-ARGS) Ở ĐÂY ---
    // Spring Boot sẽ tự động dùng Constructor này để Inject JwtProperties
    public JwtTokenProvider(JwtProperties jwtProperties) {
        this.jwtProperties = jwtProperties;
        
        // Kiểm tra xem có cấu hình RSA (Private/Public Key) không
        if (jwtProperties.getPrivateKey() != null && !jwtProperties.getPrivateKey().isEmpty()
                && jwtProperties.getPublicKey() != null && !jwtProperties.getPublicKey().isEmpty()) {
            
            this.useAsymmetricKeys = true;
            this.privateKey = loadPrivateKey(jwtProperties.getPrivateKey());
            this.publicKey = loadPublicKey(jwtProperties.getPublicKey());
            this.secretKey = null;
            log.info("JWT configured with RSA asymmetric keys");
        } else {
            // Nếu không có RSA thì dùng HMAC (Secret Key)
            this.useAsymmetricKeys = false;
            // Đảm bảo secret key đủ độ dài cho HS512 (ít nhất 64 bytes/512 bits)
            this.secretKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtProperties.getSecret()));
            this.privateKey = null;
            this.publicKey = null;
            log.info("JWT configured with HMAC symmetric key");
        }
    }

    public String generateAccessToken(Authentication authentication, String deviceId) {
        UserPrincipal userPrincipal = (UserPrincipal) authentication.getPrincipal();
        return generateAccessToken(userPrincipal, deviceId);
    }

    public String generateAccessToken(UserPrincipal userPrincipal, String deviceId) {
        Instant now = Instant.now();
        Instant expiry = now.plusMillis(jwtProperties.getAccessTokenExpirationMs());
        
        Map<String, Object> claims = new HashMap<>();
        claims.put("email", userPrincipal.getEmail());
        claims.put("roles", userPrincipal.getRoleNames());
        claims.put("authorities", userPrincipal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).collect(Collectors.toList()));
        claims.put("deviceId", deviceId);
        claims.put("type", "ACCESS");

        JwtBuilder builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(userPrincipal.getId().toString())
                .issuer(jwtProperties.getIssuer())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .claims(claims);

        if (useAsymmetricKeys) {
            builder.signWith(privateKey, Jwts.SIG.RS256);
        } else {
            builder.signWith(secretKey, Jwts.SIG.HS512);
        }
        
        return builder.compact();
    }

    public String generateRefreshToken(UserPrincipal userPrincipal, String deviceId) {
        return generateRefreshToken(userPrincipal, deviceId, false);
    }

    public String generateRefreshToken(UserPrincipal userPrincipal, String deviceId, boolean rememberMe) {
        Instant now = Instant.now();
        long expirationMs = rememberMe ? jwtProperties.getRefreshTokenExpirationMs() * 4 : jwtProperties.getRefreshTokenExpirationMs();
        Instant expiry = now.plusMillis(expirationMs);

        Map<String, Object> claims = new HashMap<>();
        claims.put("deviceId", deviceId);
        claims.put("type", "REFRESH");

        JwtBuilder builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(userPrincipal.getId().toString())
                .issuer(jwtProperties.getIssuer())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .claims(claims);

        if (useAsymmetricKeys) {
            builder.signWith(privateKey, Jwts.SIG.RS256);
        } else {
            builder.signWith(secretKey, Jwts.SIG.HS512);
        }
        
        return builder.compact();
    }

    public String generateMfaToken(UUID userId) {
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(300); // 5 phút

        Map<String, Object> claims = new HashMap<>();
        claims.put("type", "MFA_PENDING");

        JwtBuilder builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(userId.toString())
                .issuer(jwtProperties.getIssuer())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .claims(claims);

        if (useAsymmetricKeys) {
            builder.signWith(privateKey, Jwts.SIG.RS256);
        } else {
            builder.signWith(secretKey, Jwts.SIG.HS512);
        }
        
        return builder.compact();
    }

    public UUID getUserIdFromToken(String token) {
        return UUID.fromString(parseToken(token).getSubject());
    }

    public String getDeviceIdFromToken(String token) {
        return parseToken(token).get("deviceId", String.class);
    }

    public String getTokenType(String token) {
        return parseToken(token).get("type", String.class);
    }

    public String getTokenId(String token) {
        return parseToken(token).getId();
    }

    public Date getExpirationFromToken(String token) {
        return parseToken(token).getExpiration();
    }

    public boolean validateToken(String token) {
        try {
            parseToken(token);
            return true;
        } catch (SignatureException e) {
            log.error("Invalid JWT signature: {}", e.getMessage());
        } catch (MalformedJwtException e) {
            log.error("Invalid JWT token: {}", e.getMessage());
        } catch (ExpiredJwtException e) {
            log.error("JWT token is expired: {}", e.getMessage());
        } catch (UnsupportedJwtException e) {
            log.error("JWT token is unsupported: {}", e.getMessage());
        } catch (IllegalArgumentException e) {
            log.error("JWT claims string is empty: {}", e.getMessage());
        }
        return false;
    }

    public boolean validateAccessToken(String token) {
        try {
            Claims claims = parseToken(token);
            String type = claims.get("type", String.class);
            if (!"ACCESS".equals(type)) {
                log.warn("Token type mismatch: expected ACCESS, got {}", type);
                return false;
            }
            return true;
        } catch (ExpiredJwtException e) {
            log.debug("Access token expired");
            return false;
        } catch (SignatureException e) {
            log.warn("Invalid access token signature");
            return false;
        } catch (Exception e) {
            log.warn("Access token validation failed: {}", e.getMessage());
            return false;
        }
    }

    public boolean validateRefreshToken(String token) {
        try {
            Claims claims = parseToken(token);
            String type = claims.get("type", String.class);
            if (!"REFRESH".equals(type)) {
                log.warn("Token type mismatch: expected REFRESH, got {}", type);
                return false;
            }
            return true;
        } catch (ExpiredJwtException e) {
            log.debug("Refresh token expired");
            return false;
        } catch (SignatureException e) {
            log.warn("Invalid refresh token signature");
            return false;
        } catch (Exception e) {
            log.warn("Refresh token validation failed: {}", e.getMessage());
            return false;
        }
    }

    public long getRemainingTimeMillis(String token) {
        return getExpirationFromToken(token).getTime() - System.currentTimeMillis();
    }

    private Claims parseToken(String token) {
        JwtParser parser;
        if (useAsymmetricKeys) {
            parser = Jwts.parser().verifyWith(publicKey).build();
        } else {
            parser = Jwts.parser().verifyWith(secretKey).build();
        }
        return parser.parseSignedClaims(token).getPayload();
    }

    private PrivateKey loadPrivateKey(String pem) {
        try {
            String key = pem.replace("-----BEGIN PRIVATE KEY-----", "")
                            .replace("-----END PRIVATE KEY-----", "")
                            .replaceAll("\\s", "");
            byte[] keyBytes = Decoders.BASE64.decode(key);
            PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(keyBytes);
            KeyFactory kf = KeyFactory.getInstance("RSA");
            return kf.generatePrivate(spec);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load private key", e);
        }
    }

    private PublicKey loadPublicKey(String pem) {
        try {
            String key = pem.replace("-----BEGIN PUBLIC KEY-----", "")
                            .replace("-----END PUBLIC KEY-----", "")
                            .replaceAll("\\s", "");
            byte[] keyBytes = Decoders.BASE64.decode(key);
            X509EncodedKeySpec spec = new X509EncodedKeySpec(keyBytes);
            KeyFactory kf = KeyFactory.getInstance("RSA");
            return kf.generatePublic(spec);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load public key", e);
        }
    }

    public long getAccessTokenExpirationMs() {
        return jwtProperties.getAccessTokenExpirationMs();
    }

    public long getRefreshTokenExpirationMs() {
        return jwtProperties.getRefreshTokenExpirationMs();
    }
}