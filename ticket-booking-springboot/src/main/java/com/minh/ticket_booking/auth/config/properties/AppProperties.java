package com.minh.ticket_booking.auth.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {
    private String name = "Ticket Booking Auth Service";
    private String baseUrl = "http://localhost:8080";
    private String supportEmail = "support@example.com";
    private String frontendUrl = "http://localhost:3000";
    private String mailFrom = "noreply@example.com";
    private Cors cors = new Cors();

    @Data
    public static class Cors {
        private List<String> allowedOrigins = List.of("http://localhost:3000", "http://localhost:8080");
        private String allowedMethods = "GET,POST,PUT,DELETE,OPTIONS";
        private String allowedHeaders = "*";
        private boolean allowCredentials = true;
        private long maxAge = 3600;
    }
}
