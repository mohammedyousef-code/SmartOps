package com.smartops.userservice.service;

import com.smartops.userservice.domain.Department;
import com.smartops.userservice.dto.DepartmentRequest;
import com.smartops.userservice.dto.DepartmentResponse;
import com.smartops.userservice.exception.ConflictException;
import com.smartops.userservice.exception.NotFoundException;
import com.smartops.userservice.repository.DepartmentRepository;
import com.smartops.userservice.repository.UserRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class DepartmentService {

    private final DepartmentRepository departments;
    private final UserRepository users;

    public DepartmentService(DepartmentRepository departments, UserRepository users) {
        this.departments = departments;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<DepartmentResponse> list() {
        return departments.findAll(Sort.by("name")).stream().map(DepartmentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public DepartmentResponse get(Long id) {
        return DepartmentResponse.from(find(id));
    }

    @Transactional
    public DepartmentResponse create(DepartmentRequest request) {
        String name = request.name().trim();
        if (departments.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Un département nommé « " + name + " » existe déjà");
        }
        return DepartmentResponse.from(departments.save(new Department(name, request.description())));
    }

    @Transactional
    public DepartmentResponse update(Long id, DepartmentRequest request) {
        Department department = find(id);
        String name = request.name().trim();
        if (!department.getName().equalsIgnoreCase(name) && departments.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Un département nommé « " + name + " » existe déjà");
        }
        department.setName(name);
        department.setDescription(request.description());
        return DepartmentResponse.from(department);
    }

    @Transactional
    public void delete(Long id) {
        Department department = find(id);
        if (users.existsByDepartmentId(id)) {
            throw new ConflictException("Impossible de supprimer un département auquel des utilisateurs sont rattachés");
        }
        departments.delete(department);
    }

    private Department find(Long id) {
        return departments.findById(id)
                .orElseThrow(() -> new NotFoundException("Département introuvable : " + id));
    }
}
