package com.smartops.userservice.dto;

import com.smartops.userservice.domain.User;

public record UserSummary(Long id, String email, String firstName, String lastName,
                          String role, Long departmentId) {

    public static UserSummary from(User user) {
        Long departmentId = user.getDepartment() == null ? null : user.getDepartment().getId();
        return new UserSummary(user.getId(), user.getEmail(), user.getFirstName(),
                user.getLastName(), user.getRole().name(), departmentId);
    }
}
