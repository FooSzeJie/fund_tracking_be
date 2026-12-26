package com.Jayden.personal_finance_tracking_be.revenue.service;

import com.Jayden.personal_finance_tracking_be.common.exception.ResourceNotFoundException;
import com.Jayden.personal_finance_tracking_be.common.util.MoneyUtils;
import com.Jayden.personal_finance_tracking_be.common.util.YearMonthUtils;
import com.Jayden.personal_finance_tracking_be.revenue.dto.MonthlyRevenueResponse;
import com.Jayden.personal_finance_tracking_be.revenue.dto.UpsertMonthlyRevenueRequest;
import com.Jayden.personal_finance_tracking_be.revenue.entity.MonthlyRevenue;
import com.Jayden.personal_finance_tracking_be.revenue.mapper.MonthlyRevenueMapper;
import com.Jayden.personal_finance_tracking_be.revenue.repository.MonthlyRevenueRepository;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.time.YearMonth;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MonthlyRevenueService {

    private final MonthlyRevenueRepository monthlyRevenueRepository;
    private final UserRepository userRepository;
    private final MonthlyRevenueMapper monthlyRevenueMapper;

    @Transactional(readOnly = true)
    public MonthlyRevenueResponse getForMonth(UUID userId, String rawYearMonth) {
        YearMonth parsed = YearMonthUtils.parseOrThrow(rawYearMonth);
        String yearMonth = parsed.toString();

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        return monthlyRevenueRepository.findByUserIdAndYearMonth(userId, yearMonth)
                .map(monthlyRevenueMapper::toResponse)
                .orElseGet(() -> monthlyRevenueMapper.toDefaultResponse(yearMonth, user));
    }

    @Transactional
    public MonthlyRevenueResponse upsertForMonth(
            UUID userId,
            String rawYearMonth,
            UpsertMonthlyRevenueRequest request
    ) {
        YearMonth parsed = YearMonthUtils.parseOrThrow(rawYearMonth);
        String yearMonth = parsed.toString();

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        MonthlyRevenue entity = monthlyRevenueRepository.findByUserIdAndYearMonth(userId, yearMonth)
                .orElseGet(() -> MonthlyRevenue.builder()
                        .user(user)
                        .yearMonth(yearMonth)
                        .build());

        entity.setAmount(MoneyUtils.toStorageScale(request.amount()));
        entity.setCurrency(user.getBaseCurrency());
        entity.setNote(request.note());

        MonthlyRevenue saved = monthlyRevenueRepository.save(entity);
        return monthlyRevenueMapper.toResponse(saved);
    }

    @Transactional
    public void deleteForMonth(UUID userId, String rawYearMonth) {
        YearMonth parsed = YearMonthUtils.parseOrThrow(rawYearMonth);
        monthlyRevenueRepository.deleteByUserIdAndYearMonth(userId, parsed.toString());
    }
}
