package com.Jayden.personal_finance_tracking_be.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "email is required")
        @Email(message = "email must be a valid email address")
        @Size(max = 255, message = "email must not exceed 255 characters")
        String email,

        @NotBlank(message = "code is required")
        @Pattern(regexp = "^[0-9]{6}$", message = "code must be a 6-digit verification code")
        String code,

        @NotBlank(message = "newPassword is required")
        @Size(min = 6, max = 100, message = "newPassword must be between 6 and 100 characters")
        String newPassword
) {
    public ResetPasswordRequest {
        email = email == null ? null : email.trim();
        code = code == null ? null : code.trim();
    }
}
