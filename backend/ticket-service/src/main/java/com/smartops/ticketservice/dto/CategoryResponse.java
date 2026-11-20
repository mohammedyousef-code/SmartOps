package com.smartops.ticketservice.dto;

import com.smartops.ticketservice.domain.Category;

public record CategoryResponse(Long id, String code, String name, String requiredSkillCode, boolean active) {

    public static CategoryResponse from(Category c) {
        return new CategoryResponse(c.getId(), c.getCode(), c.getName(), c.getRequiredSkillCode(), c.isActive());
    }
}
