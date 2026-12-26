package com.Jayden.personal_finance_tracking_be.category.mapper;

import com.Jayden.personal_finance_tracking_be.category.dto.CategoryResponse;
import com.Jayden.personal_finance_tracking_be.category.entity.Category;
import org.springframework.stereotype.Component;

@Component
public class CategoryMapper {

    public CategoryResponse toResponse(Category category) {
        return new CategoryResponse(
                category.getId(),
                category.getName(),
                category.getIcon(),
                category.getColor(),
                category.isSystem(),
                category.isArchived()
        );
    }
}
