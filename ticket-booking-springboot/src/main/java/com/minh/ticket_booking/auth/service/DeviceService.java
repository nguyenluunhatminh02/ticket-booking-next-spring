package com.minh.ticket_booking.auth.service;

import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.entity.UserDevice;
import com.minh.ticket_booking.auth.exception.DeviceLimitExceededException;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.auth.repository.UserDeviceRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua_parser.Client;
import ua_parser.Parser;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceService {

    private final UserDeviceRepository userDeviceRepository;
    private final TokenService tokenService;
    private final SecurityProperties securityProperties;
    private final Parser uaParser;

    @Transactional
    public UserDevice registerDevice(UUID userId, String deviceId, String deviceName,
                                      String deviceType, HttpServletRequest request) {
        if (deviceId == null || deviceId.isEmpty()) {
            deviceId = UUID.randomUUID().toString();
        }

        int maxDevices = securityProperties.getMaxDevicesPerUser();
        long activeDevices = userDeviceRepository.countActiveDevices(userId);

        Optional<UserDevice> existingDevice = userDeviceRepository.findByUserIdAndDeviceId(userId, deviceId);

        if (existingDevice.isEmpty() && activeDevices >= maxDevices) {
            throw new DeviceLimitExceededException(maxDevices, (int) activeDevices);
        }

        String userAgent = request.getHeader("User-Agent");
        DeviceInfo deviceInfo = parseUserAgent(userAgent);
        String ipAddress = getClientIpAddress(request);

        UserDevice device;
        if (existingDevice.isPresent()) {
            device = existingDevice.get();
            device.setDeviceName(deviceName != null ? deviceName : deviceInfo.getDeviceName());
            device.setBrowser(deviceInfo.getBrowser());
            device.setBrowserVersion(deviceInfo.getBrowserVersion());
            device.setOperatingSystem(deviceInfo.getOperatingSystem());
            device.setOsVersion(deviceInfo.getOsVersion());
            device.setIpAddress(ipAddress);
            device.setLastActiveAt(Instant.now());
            device.setActive(true);
            device.setUserAgent(userAgent);
        } else {
            device = UserDevice.builder()
                    .userId(userId).deviceId(deviceId)
                    .deviceName(deviceName != null ? deviceName : deviceInfo.getDeviceName())
                    .deviceType(deviceType != null ? deviceType : deviceInfo.getDeviceType())
                    .browser(deviceInfo.getBrowser()).browserVersion(deviceInfo.getBrowserVersion())
                    .operatingSystem(deviceInfo.getOperatingSystem()).osVersion(deviceInfo.getOsVersion())
                    .ipAddress(ipAddress).userAgent(userAgent)
                    .active(true).trusted(false).lastActiveAt(Instant.now())
                    .build();
        }

        device = userDeviceRepository.save(device);
        log.info("Registered device {} for user {}", deviceId, userId);
        return device;
    }

    public List<UserDevice> getActiveDevices(UUID userId) {
        return userDeviceRepository.findByUserIdAndActive(userId, true);
    }

    @Transactional
    public void deactivateDevice(UUID userId, String deviceId) {
        tokenService.revokeDeviceSession(userId, deviceId);
    }

    @Transactional
    public void deactivateAllDevices(UUID userId) {
        tokenService.revokeAllSessions(userId);
    }

    @Transactional
    public void deactivateOtherDevices(UUID userId, String currentDeviceId) {
        tokenService.revokeOtherSessions(userId, currentDeviceId);
    }

    @Transactional
    public void trustDevice(UUID userId, String deviceId) {
        userDeviceRepository.findByUserIdAndDeviceId(userId, deviceId)
                .ifPresent(device -> {
                    device.setTrusted(true);
                    userDeviceRepository.save(device);
                });
    }

    public boolean isDeviceTrusted(UUID userId, String deviceId) {
        return userDeviceRepository.findByUserIdAndDeviceId(userId, deviceId)
                .map(UserDevice::isTrusted).orElse(false);
    }

    @Transactional
    public void untrustDevice(UUID userId, String deviceId) {
        userDeviceRepository.findByUserIdAndDeviceId(userId, deviceId)
                .ifPresent(device -> {
                    device.setTrusted(false);
                    userDeviceRepository.save(device);
                });
    }

    @Transactional
    public void renameDevice(UUID userId, String deviceId, String newName) {
        UserDevice device = userDeviceRepository.findByUserIdAndDeviceId(userId, deviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Device", "deviceId", deviceId));
        device.setDeviceName(newName);
        userDeviceRepository.save(device);
    }

    public int getActiveSessionCount(UUID userId) {
        return tokenService.getActiveSessionCount(userId);
    }

    // === PARSE USER-AGENT ===
    private DeviceInfo parseUserAgent(String userAgent) {
        DeviceInfo info = new DeviceInfo();
        if (userAgent == null || userAgent.isEmpty()) {
            info.setDeviceName("Unknown Device");
            info.setDeviceType("UNKNOWN");
            return info;
        }
        try {
            Client client = uaParser.parse(userAgent);
            info.setBrowser(client.userAgent.family);
            info.setBrowserVersion(client.userAgent.major);
            info.setOperatingSystem(client.os.family);
            info.setOsVersion(client.os.major);

            String os = client.os.family.toLowerCase();
            String device = client.device.family.toLowerCase();
            if (device.contains("iphone") || device.contains("ipad") || os.contains("ios")) {
                info.setDeviceType("MOBILE_IOS");
            } else if (os.contains("android")) {
                info.setDeviceType("MOBILE_ANDROID");
            } else if (os.contains("windows") || os.contains("mac") || os.contains("linux")) {
                info.setDeviceType("DESKTOP");
            } else {
                info.setDeviceType("WEB");
            }
            info.setDeviceName(String.format("%s on %s", info.getBrowser(), info.getOperatingSystem()));
        } catch (Exception e) {
            info.setDeviceName("Unknown Device");
            info.setDeviceType("UNKNOWN");
        }
        return info;
    }

    private String getClientIpAddress(HttpServletRequest request) {
        String[] headers = {"X-Forwarded-For", "Proxy-Client-IP", "WL-Proxy-Client-IP",
                "HTTP_X_FORWARDED_FOR", "HTTP_X_FORWARDED", "HTTP_FORWARDED_FOR",
                "HTTP_FORWARDED", "HTTP_CLIENT_IP", "HTTP_VIA", "REMOTE_ADDR"};
        for (String header : headers) {
            String ip = request.getHeader(header);
            if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
                if (ip.contains(",")) ip = ip.split(",")[0].trim();
                return ip;
            }
        }
        return request.getRemoteAddr();
    }

    @lombok.Data
    private static class DeviceInfo {
        private String deviceName;
        private String deviceType;
        private String browser;
        private String browserVersion;
        private String operatingSystem;
        private String osVersion;
    }
}
