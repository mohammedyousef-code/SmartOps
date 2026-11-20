package com.smartops.userservice.dto;

import com.smartops.userservice.domain.Skill;
import com.smartops.userservice.domain.TechnicianProfile;
import com.smartops.userservice.domain.User;

import java.util.List;

public record TechnicianResponse(Long userId, String email, String firstName, String lastName, Long departmentId,
                                 String availability, int maxConcurrentTickets, List<String> skills) {

    public static TechnicianResponse from(TechnicianProfile profile) {
        User user = profile.getUser();
        Long departmentId = user.getDepartment() == null ? null : user.getDepartment().getId();
        List<String> skillCodes = profile.getSkills().stream().map(Skill::getCode).sorted().toList();
        return new TechnicianResponse(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(),
                departmentId, profile.getAvailability().name(), profile.getMaxConcurrentTickets(), skillCodes);
    }
}
