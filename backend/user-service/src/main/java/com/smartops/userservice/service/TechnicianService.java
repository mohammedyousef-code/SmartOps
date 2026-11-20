package com.smartops.userservice.service;

import com.smartops.userservice.domain.Availability;
import com.smartops.userservice.domain.Role;
import com.smartops.userservice.domain.Skill;
import com.smartops.userservice.domain.TechnicianProfile;
import com.smartops.userservice.domain.User;
import com.smartops.userservice.dto.TechnicianResponse;
import com.smartops.userservice.dto.UpdateTechnicianProfileRequest;
import com.smartops.userservice.exception.ConflictException;
import com.smartops.userservice.exception.NotFoundException;
import com.smartops.userservice.repository.SkillRepository;
import com.smartops.userservice.repository.TechnicianProfileRepository;
import com.smartops.userservice.repository.UserRepository;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

@Service
public class TechnicianService {

    private final TechnicianProfileRepository profiles;
    private final UserRepository users;
    private final SkillRepository skills;

    public TechnicianService(TechnicianProfileRepository profiles, UserRepository users, SkillRepository skills) {
        this.profiles = profiles;
        this.users = users;
        this.skills = skills;
    }

    /** Techniciens actifs, filtrables par département, disponibilité et compétence (base de l'assignation). */
    @Transactional(readOnly = true)
    public List<TechnicianResponse> search(Long departmentId, Availability availability, String skillCode) {
        Specification<TechnicianProfile> spec = (root, query, cb) -> {
            if (query != null) {
                query.distinct(true);
            }
            Join<TechnicianProfile, User> user = root.join("user");
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(user.get("role"), Role.TECHNICIAN));
            predicates.add(cb.equal(user.get("active"), true));
            if (departmentId != null) {
                predicates.add(cb.equal(user.get("department").get("id"), departmentId));
            }
            if (availability != null) {
                predicates.add(cb.equal(root.get("availability"), availability));
            }
            if (skillCode != null && !skillCode.isBlank()) {
                predicates.add(cb.equal(root.join("skills").get("code"), skillCode.trim().toUpperCase(Locale.ROOT)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return profiles.findAll(spec, Sort.by("userId")).stream().map(TechnicianResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public TechnicianResponse get(Long userId) {
        return TechnicianResponse.from(profiles.findById(userId)
                .orElseThrow(() -> new NotFoundException("Profil technicien introuvable : " + userId)));
    }

    @Transactional
    public TechnicianResponse updateProfile(Long userId, UpdateTechnicianProfileRequest request) {
        User user = users.findById(userId)
                .orElseThrow(() -> new NotFoundException("Utilisateur introuvable : " + userId));
        if (user.getRole() != Role.TECHNICIAN) {
            throw new ConflictException("Cet utilisateur n'a pas le rôle TECHNICIAN");
        }

        Set<String> codes = request.skillCodes().stream()
                .map(c -> c.trim().toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());
        List<Skill> found = skills.findByCodeIn(codes);
        if (found.size() != codes.size()) {
            Set<String> missing = new TreeSet<>(codes);
            found.forEach(s -> missing.remove(s.getCode()));
            throw new NotFoundException("Compétences inconnues : " + missing);
        }

        TechnicianProfile profile = profiles.findById(userId).orElseGet(() -> new TechnicianProfile(user));
        profile.setAvailability(request.availability());
        profile.setMaxConcurrentTickets(request.maxConcurrentTickets());
        profile.setSkills(new HashSet<>(found));
        return TechnicianResponse.from(profiles.save(profile));
    }
}
