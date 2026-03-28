package com.minh.ticket_booking.booking.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter @Setter
@Configuration
@ConfigurationProperties(prefix = "stripe")
public class StripeProperties {
    private String secretKey = "";
    private String publishableKey = "";
    private String webhookSecret = "";
    private String currency = "usd";
}
