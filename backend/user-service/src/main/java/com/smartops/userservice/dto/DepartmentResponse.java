package com.smartops.userservice.dto;

import com.smartops.userservice.domain.Department;

public record DepartmentResponse(Long id, String name, String description) {

    public static DepartmentResponse from(Department d) {
        return new DepartmentResponse(d.getId(), d.getName(), d.getDescription());
    }
}
