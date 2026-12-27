package com.Jayden.personal_finance_tracking_be.paymentmethod.service;

import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
import com.Jayden.personal_finance_tracking_be.common.exception.ConflictException;
import com.Jayden.personal_finance_tracking_be.common.exception.ForbiddenException;
import com.Jayden.personal_finance_tracking_be.common.exception.ResourceNotFoundException;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.paymentmethod.dto.CreatePaymentMethodRequest;
import com.Jayden.personal_finance_tracking_be.paymentmethod.dto.PaymentMethodResponse;
import com.Jayden.personal_finance_tracking_be.paymentmethod.dto.UpdatePaymentMethodRequest;
import com.Jayden.personal_finance_tracking_be.paymentmethod.entity.PaymentMethod;
import com.Jayden.personal_finance_tracking_be.paymentmethod.mapper.PaymentMethodMapper;
import com.Jayden.personal_finance_tracking_be.paymentmethod.repository.PaymentMethodRepository;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentMethodService {

    private final PaymentMethodRepository paymentMethodRepository;
    private final UserRepository userRepository;
    private final ExpenseRepository expenseRepository;
    private final PaymentMethodMapper paymentMethodMapper;

    @Transactional(readOnly = true)
    public List<PaymentMethodResponse> listPaymentMethods(UUID userId, boolean includeArchived) {
        return paymentMethodRepository.findAllAccessibleByUser(userId, includeArchived)
                .stream()
                .map(paymentMethodMapper::toResponse)
                .toList();
    }

    @Transactional
    public PaymentMethodResponse createPaymentMethod(UUID userId, CreatePaymentMethodRequest request) {
        if (paymentMethodRepository.existsActiveNameForUser(userId, request.name(), null)) {
            throw new ConflictException("A payment method with the name '" + request.name() + "' already exists");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        PaymentMethod paymentMethod = PaymentMethod.builder()
                .user(user)
                .name(request.name())
                .icon(request.icon() != null ? request.icon() : "wallet")
                .system(false)
                .archived(false)
                .build();

        return paymentMethodMapper.toResponse(paymentMethodRepository.save(paymentMethod));
    }

    @Transactional
    public PaymentMethodResponse updatePaymentMethod(
            UUID userId,
            UUID paymentMethodId,
            UpdatePaymentMethodRequest request
    ) {
        PaymentMethod paymentMethod = loadMutableUserPaymentMethod(userId, paymentMethodId);

        if (request.name() != null) {
            String trimmedName = request.name().trim();
            if (trimmedName.isEmpty()) {
                throw new BadRequestException("name must not be blank");
            }
            if (paymentMethodRepository.existsActiveNameForUser(userId, trimmedName, paymentMethodId)) {
                throw new ConflictException("A payment method with the name '" + trimmedName + "' already exists");
            }
            paymentMethod.setName(trimmedName);
        }

        if (request.icon() != null) {
            paymentMethod.setIcon(request.icon());
        }

        if (request.isArchived() != null) {
            paymentMethod.setArchived(request.isArchived());
        }

        return paymentMethodMapper.toResponse(paymentMethodRepository.save(paymentMethod));
    }

    @Transactional
    public void deletePaymentMethod(UUID userId, UUID paymentMethodId) {
        PaymentMethod paymentMethod = loadMutableUserPaymentMethod(userId, paymentMethodId);

        if (expenseRepository.existsByPaymentMethodId(paymentMethodId)) {
            paymentMethod.setArchived(true);
            paymentMethodRepository.save(paymentMethod);
            return;
        }

        paymentMethodRepository.delete(paymentMethod);
    }

    private PaymentMethod loadMutableUserPaymentMethod(UUID userId, UUID paymentMethodId) {
        PaymentMethod paymentMethod = paymentMethodRepository.findAccessibleById(paymentMethodId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment method not found"));

        if (paymentMethod.isSystem()) {
            throw new ForbiddenException("System default payment methods are read-only");
        }
        return paymentMethod;
    }
}
