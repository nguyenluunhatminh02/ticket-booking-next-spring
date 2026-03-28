package com.minh.ticket_booking.auth.service;

import com.minh.ticket_booking.auth.config.properties.AppProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;
    private final AppProperties appProperties;

    @Async("emailExecutor")
    public void sendVerificationEmail(String to, String firstName, String verificationToken) {
        String verificationUrl = appProperties.getBaseUrl() + "/api/v1/auth/verify-email?token=" + verificationToken;
        Map<String, Object> variables = Map.of(
                "firstName", firstName, "verificationUrl", verificationUrl,
                "appName", appProperties.getName(), "expirationHours", 24);
        sendTemplatedEmail(to, "Verify your email address", "email/verification", variables);
    }

    @Async("emailExecutor")
    public void sendPasswordResetEmail(String to, String firstName, String resetToken) {
        String resetUrl = appProperties.getBaseUrl() + "/reset-password?token=" + resetToken;
        Map<String, Object> variables = Map.of(
                "firstName", firstName, "resetUrl", resetUrl,
                "appName", appProperties.getName(), "expirationMinutes", 30);
        sendTemplatedEmail(to, "Reset your password", "email/password-reset", variables);
    }

    @Async("emailExecutor")
    public void sendPasswordChangedEmail(String to, String firstName) {
        Map<String, Object> variables = Map.of(
                "firstName", firstName, "appName", appProperties.getName(),
                "supportEmail", "support@" + appProperties.getName().toLowerCase().replace(" ", "") + ".com");
        sendTemplatedEmail(to, "Your password has been changed", "email/password-changed", variables);
    }

    @Async("emailExecutor")
    public void sendNewDeviceLoginEmail(String to, String firstName, String deviceName,
                                         String ipAddress, String location) {
        Map<String, Object> variables = Map.of(
                "firstName", firstName, "deviceName", deviceName,
                "ipAddress", ipAddress, "location", location != null ? location : "Unknown",
                "appName", appProperties.getName());
        sendTemplatedEmail(to, "New device login detected", "email/new-device-login", variables);
    }

    @Async("emailExecutor")
    public void sendAccountLockedEmail(String to, String firstName, int lockDurationMinutes) {
        Map<String, Object> variables = Map.of(
                "firstName", firstName, "lockDuration", lockDurationMinutes,
                "appName", appProperties.getName());
        sendTemplatedEmail(to, "Account locked - Security Alert", "email/account-locked", variables);
    }

    private void sendTemplatedEmail(String to, String subject, String templateName,
                                     Map<String, Object> variables) {
        try {
            Context context = new Context();
            context.setVariables(variables);
            String htmlContent = templateEngine.process(templateName, context);

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(appProperties.getMailFrom());
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlContent, true);

            mailSender.send(message);
        } catch (MessagingException e) {
            log.error("Failed to send email to {}: {}", to, e.getMessage());
            throw new RuntimeException("Failed to send email", e);
        }
    }

    @Async("emailExecutor")
    public void sendPlainEmail(String to, String subject, String body) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(appProperties.getMailFrom());
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(body, false);
            mailSender.send(message);
        } catch (MessagingException e) {
            log.error("Failed to send email to {}: {}", to, e.getMessage());
            throw new RuntimeException("Failed to send email", e);
        }
    }

    @Async("emailExecutor")
    public void sendPaymentSuccessEmail(String to, String firstName, Map<String, Object> paymentDetails) {
        Map<String, Object> variables = new java.util.HashMap<>(paymentDetails);
        variables.put("firstName", firstName);
        variables.put("appName", appProperties.getName());
        variables.put("ticketsUrl", appProperties.getFrontendUrl() + "/tickets");
        sendTemplatedEmail(to, "Payment Confirmed - " + paymentDetails.getOrDefault("eventName", "Your Event"), "email/payment-success", variables);
    }

    @Async("emailExecutor")
    public void sendPaymentFailedEmail(String to, String firstName, Map<String, Object> paymentDetails) {
        Map<String, Object> variables = new java.util.HashMap<>(paymentDetails);
        variables.put("firstName", firstName);
        variables.put("appName", appProperties.getName());
        variables.put("retryUrl", appProperties.getFrontendUrl() + "/reservations");
        sendTemplatedEmail(to, "Payment Failed - Action Required", "email/payment-failed", variables);
    }

    @Async("emailExecutor")
    public void sendRefundProcessedEmail(String to, String firstName, Map<String, Object> refundDetails) {
        Map<String, Object> variables = new java.util.HashMap<>(refundDetails);
        variables.put("firstName", firstName);
        variables.put("appName", appProperties.getName());
        variables.put("eventsUrl", appProperties.getFrontendUrl() + "/events");
        sendTemplatedEmail(to, "Refund Processed - " + refundDetails.getOrDefault("eventName", "Your Event"), "email/refund-processed", variables);
    }

    @Async("emailExecutor")
    public void sendPostEventThanksEmail(String to, String firstName, Map<String, Object> eventDetails) {
        Map<String, Object> variables = new java.util.HashMap<>(eventDetails);
        variables.put("firstName", firstName);
        variables.put("appName", appProperties.getName());
        variables.put("eventsUrl", appProperties.getFrontendUrl() + "/events");
        sendTemplatedEmail(to, "Thank You for Attending " + eventDetails.getOrDefault("eventName", ""), "email/post-event-thanks", variables);
    }

    @Async("emailExecutor")
    public void sendTicketConfirmationEmail(String to, String firstName, Map<String, Object> ticketDetails) {
        Map<String, Object> variables = new java.util.HashMap<>(ticketDetails);
        variables.put("firstName", firstName);
        variables.put("appName", appProperties.getName());
        variables.put("ticketsUrl", appProperties.getFrontendUrl() + "/tickets");
        sendTemplatedEmail(to, "Your Tickets for " + ticketDetails.getOrDefault("eventName", ""), "email/ticket-confirmation", variables);
    }
}
