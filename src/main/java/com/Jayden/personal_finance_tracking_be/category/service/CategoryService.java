package com.Jayden.personal_finance_tracking_be.category.service;

import com.Jayden.personal_finance_tracking_be.category.dto.CategoryResponse;
import com.Jayden.personal_finance_tracking_be.category.dto.CreateCategoryRequest;
import com.Jayden.personal_finance_tracking_be.category.dto.UpdateCategoryRequest;
import com.Jayden.personal_finance_tracking_be.category.entity.Category;
import com.Jayden.personal_finance_tracking_be.category.mapper.CategoryMapper;
import com.Jayden.personal_finance_tracking_be.category.repository.CategoryRepository;
import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
import com.Jayden.personal_finance_tracking_be.common.exception.ConflictException;
import com.Jayden.personal_finance_tracking_be.common.exception.ForbiddenException;
import com.Jayden.personal_finance_tracking_be.common.exception.ResourceNotFoundException;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final ExpenseRepository expenseRepository;
    private final CategoryMapper categoryMapper;

    @Transactional(readOnly = true)
    public List<CategoryResponse> listCategories(UUID userId, boolean includeArchived) {
        return categoryRepository.findAllAccessibleByUser(userId, includeArchived)
                .stream()
                .map(categoryMapper::toResponse)
                .toList();
    }

    @Transactional
    public CategoryResponse createCategory(UUID userId, CreateCategoryRequest request) {
        if (categoryRepository.existsActiveNameForUser(userId, request.name(), null)) {
            throw new ConflictException("A category with the name '" + request.name() + "' already exists");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Category category = Category.builder()
                .user(user)
                .name(request.name())
                .icon(request.icon() != null ? request.icon() : "category")
                .color(request.color() != null ? request.color() : "#6B7280")
                .system(false)
                .archived(false)
                .build();

        return categoryMapper.toResponse(categoryRepository.save(category));
    }

    @Transactional
    public CategoryResponse updateCategory(UUID userId, UUID categoryId, UpdateCategoryRequest request) {
        Category category = loadMutableUserCategory(userId, categoryId);

        if (request.name() != null) {
            String trimmedName = request.name().trim();
            if (trimmedName.isEmpty()) {
                throw new BadRequestException("name must not be blank");
            }
            if (categoryRepository.existsActiveNameForUser(userId, trimmedName, categoryId)) {
                throw new ConflictException("A category with the name '" + trimmedName + "' already exists");
            }
            category.setName(trimmedName);
        }

        if (request.icon() != null) {
            category.setIcon(request.icon());
        }

        if (request.color() != null) {
            category.setColor(request.color());
        }

        if (request.isArchived() != null) {
            category.setArchived(request.isArchived());
        }

        return categoryMapper.toResponse(categoryRepository.save(category));
    }

    @Transactional
    public void deleteCategory(UUID userId, UUID categoryId) {
        Category category = loadMutableUserCategory(userId, categoryId);

        if (expenseRepository.existsByCategoryId(categoryId)) {
            category.setArchived(true);
            categoryRepository.save(category);
            return;
        }

        categoryRepository.delete(category);
    }

    private Category loadMutableUserCategory(UUID userId, UUID categoryId) {
        Category category = categoryRepository.findAccessibleById(categoryId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));

        if (category.isSystem()) {
            throw new ForbiddenException("System default categories are read-only");
        }
        return category;
    }
}
