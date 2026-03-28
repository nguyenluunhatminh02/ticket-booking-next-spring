package com.minh.ticket_booking.booking.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter @Setter
@Configuration
@ConfigurationProperties(prefix = "paypal")
public class PaypalProperties {
    private String mode = "sandbox";
    private String clientId = "";
    private String clientSecret = "";
    private String returnUrl = "";
    private String cancelUrl = "";
    private String webhookId = "";
}
