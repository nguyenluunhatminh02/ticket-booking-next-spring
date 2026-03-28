package com.minh.ticket_booking.auth.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LoginHistoryResponse {
    private String id;
    private String ipAddress;
    private String deviceInfo;
    private boolean success;
    private String failureReason;
    private Instant attemptedAt;
}
