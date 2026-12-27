package com.Jayden.personal_finance_tracking_be.admin.controller;

import com.Jayden.personal_finance_tracking_be.admin.dto.AdminAuthResponse;
import com.Jayden.personal_finance_tracking_be.admin.dto.AdminProfileResponse;
import com.Jayden.personal_finance_tracking_be.admin.service.AdminAuthService;
import com.Jayden.personal_finance_tracking_be.auth.dto.LoginRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.LogoutRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.RefreshTokenRequest;
import com.Jayden.personal_finance_tracking_be.security.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/auth")
@RequiredArgsConstructor
public class AdminAuthController {

    private final AdminAuthService adminAuthService;

    @PostMapping("/login")
    public ResponseEntity<AdminAuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(adminAuthService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AdminAuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(adminAuthService.refresh(request));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody(required = false) LogoutRequest request) {
        adminAuthService.logout(SecurityUtils.currentUserId(), request);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public ResponseEntity<AdminProfileResponse> me() {
        return ResponseEntity.ok(adminAuthService.getCurrentAdmin(SecurityUtils.currentUserId()));
    }
}
