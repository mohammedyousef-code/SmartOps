package com.smartops.userservice.dto;

import com.smartops.userservice.domain.User;

import java.time.Instant;

public record UserResponse(Long id, String email, String firstName, String lastName, String role,
                           Long departmentId, String departmentName, boolean active, Instant createdAt) {

    public static UserResponse from(User user) {
        Long departmentId = user.getDepartment() == null ? null : user.getDepartment().getId();
        String departmentName = user.getDepartment() == null ? null : user.getDepartment().getName();
        return new UserResponse(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(),
                user.getRole().name(), departmentId, departmentName, user.isActive(), user.getCreatedAt());
    }
}
