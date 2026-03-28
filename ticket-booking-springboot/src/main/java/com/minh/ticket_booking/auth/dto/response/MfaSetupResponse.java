package com.minh.ticket_booking.auth.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MfaSetupResponse {
    private String secret;
    private String qrCodeImage;
    private String manualEntryKey;
    private String[] backupCodes;
}
