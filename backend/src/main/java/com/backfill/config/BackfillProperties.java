package com.backfill.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("backfill")
public record BackfillProperties(
        @NotNull @Size(min = 32, message = "JWT_SECRET must be set and at least 32 characters long") String jwtSecret,
        @NotNull Duration jwtTtl,
        @NotNull Duration offerTtl,
        @NotNull Duration minOfferLead,
        boolean demoMode,
        @Email String adminEmail,
        String adminPassword) {

    // same rules as the registration form
    @AssertTrue(message = "ADMIN_PASSWORD must have at least 8 characters and at most 72 bytes")
    boolean isAdminPasswordValid() {
        return !StringUtils.hasText(adminEmail) || (adminPassword != null && adminPassword.length() >= 8
                && adminPassword.getBytes(StandardCharsets.UTF_8).length <= 72);
    }
}
