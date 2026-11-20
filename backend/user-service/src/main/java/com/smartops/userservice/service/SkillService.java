package com.smartops.userservice.service;

import com.smartops.userservice.domain.Skill;
import com.smartops.userservice.dto.SkillRequest;
import com.smartops.userservice.dto.SkillResponse;
import com.smartops.userservice.exception.ConflictException;
import com.smartops.userservice.repository.SkillRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SkillService {

    private final SkillRepository skills;

    public SkillService(SkillRepository skills) {
        this.skills = skills;
    }

    @Transactional(readOnly = true)
    public List<SkillResponse> list() {
        return skills.findAll(Sort.by("code")).stream().map(SkillResponse::from).toList();
    }

    @Transactional
    public SkillResponse create(SkillRequest request) {
        if (skills.existsByCode(request.code())) {
            throw new ConflictException("La compétence " + request.code() + " existe déjà");
        }
        return SkillResponse.from(skills.save(new Skill(request.code(), request.label().trim())));
    }
}
