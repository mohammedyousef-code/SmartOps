package com.smartops.userservice.dto;

import com.smartops.userservice.domain.Skill;

public record SkillResponse(Long id, String code, String label) {

    public static SkillResponse from(Skill s) {
        return new SkillResponse(s.getId(), s.getCode(), s.getLabel());
    }
}
