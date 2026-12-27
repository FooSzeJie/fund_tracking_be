package com.Jayden.personal_finance_tracking_be.user.service;

import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
import com.Jayden.personal_finance_tracking_be.common.exception.ResourceNotFoundException;
import com.Jayden.personal_finance_tracking_be.user.dto.UpdateUserProfileRequest;
import com.Jayden.personal_finance_tracking_be.user.dto.UserProfileResponse;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.mapper.UserMapper;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return userMapper.toProfileResponse(user);
    }

    @Transactional
    public UserProfileResponse updateProfile(UUID userId, UpdateUserProfileRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (request.displayName() != null) {
            String trimmedName = request.displayName().trim();
            if (trimmedName.isEmpty()) {
                throw new BadRequestException("displayName must not be blank");
            }
            user.setDisplayName(trimmedName);
        }

        if (request.baseCurrency() != null) {
            user.setBaseCurrency(request.baseCurrency().trim().toUpperCase(Locale.ROOT));
        }

        if (request.defaultMonthlyRevenue() != null) {
            user.setDefaultMonthlyRevenue(request.defaultMonthlyRevenue().setScale(4, RoundingMode.HALF_UP));
        }

        if (request.themeMode() != null) {
            user.setThemeMode(request.themeMode());
        }

        if (request.language() != null) {
            user.setLanguage(request.language().trim().toLowerCase(Locale.ROOT));
        }

        User saved = userRepository.save(user);
        return userMapper.toProfileResponse(saved);
    }
}
