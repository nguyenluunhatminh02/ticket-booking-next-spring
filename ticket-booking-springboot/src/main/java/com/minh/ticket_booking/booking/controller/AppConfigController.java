package com.minh.ticket_booking.booking.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/config")
public class AppConfigController {

    @Value("${app.mapbox.access-token:}")
    private String mapboxAccessToken;

    @GetMapping("/mapbox")
    public ResponseEntity<Map<String, String>> getMapboxConfig() {
        return ResponseEntity.ok(Map.of("accessToken", mapboxAccessToken));
    }
}
