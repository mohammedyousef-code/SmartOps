package com.smartops.userservice.service;

import com.smartops.userservice.domain.Department;
import com.smartops.userservice.domain.Role;
import com.smartops.userservice.domain.TechnicianProfile;
import com.smartops.userservice.domain.User;
import com.smartops.userservice.dto.ChangePasswordRequest;
import com.smartops.userservice.dto.CreateUserRequest;
import com.smartops.userservice.dto.PageResponse;
import com.smartops.userservice.dto.UpdateProfileRequest;
import com.smartops.userservice.dto.UpdateUserRequest;
import com.smartops.userservice.dto.UserResponse;
import com.smartops.userservice.exception.BadRequestException;
import com.smartops.userservice.exception.ConflictException;
import com.smartops.userservice.exception.NotFoundException;
import com.smartops.userservice.repository.DepartmentRepository;
import com.smartops.userservice.repository.RefreshTokenRepository;
import com.smartops.userservice.repository.TechnicianProfileRepository;
import com.smartops.userservice.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class UserService {

    private final UserRepository users;
    private final DepartmentRepository departments;
    private final TechnicianProfileRepository profiles;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final UserEvents events;

    public UserService(UserRepository users, DepartmentRepository departments,
                       TechnicianProfileRepository profiles, RefreshTokenRepository refreshTokens,
                       PasswordEncoder passwordEncoder, UserEvents events) {
        this.users = users;
        this.departments = departments;
        this.profiles = profiles;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> search(Role role, Long departmentId, Boolean active, String q, Pageable pageable) {
        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (role != null) {
                predicates.add(cb.equal(root.get("role"), role));
            }
            if (departmentId != null) {
                predicates.add(cb.equal(root.get("department").get("id"), departmentId));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("email")), like),
                        cb.like(cb.lower(root.get("firstName")), like),
                        cb.like(cb.lower(root.get("lastName")), like)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<User> page = users.findAll(spec, pageable);
        return PageResponse.from(page.map(UserResponse::from));
    }

    @Transactional(readOnly = true)
    public UserResponse get(Long id) {
        return UserResponse.from(find(id));
    }

    @Transactional
    public UserResponse create(CreateUserRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Un compte existe déjà avec cet email");
        }
        Department department = resolveDepartment(request.departmentId());
        User user = users.save(new User(email, passwordEncoder.encode(request.password()),
                request.firstName().trim(), request.lastName().trim(), request.role(), department));
        if (user.getRole() == Role.TECHNICIAN) {
            ensureTechnicianProfile(user);
        }
        events.created(user);
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse update(Long id, UpdateUserRequest request, Long actorId) {
        User user = find(id);
        if (id.equals(actorId) && request.role() != user.getRole()) {
            throw new ConflictException("Vous ne pouvez pas modifier votre propre rôle");
        }
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setRole(request.role());
        user.setDepartment(resolveDepartment(request.departmentId()));
        if (user.getRole() == Role.TECHNICIAN) {
            ensureTechnicianProfile(user);
        }
        events.updated(user);
        return UserResponse.from(user);
    }

    /**
     * Active ou désactive un compte. La désactivation révoque tous les refresh tokens ;
     * l'access token déjà émis reste valide jusqu'à son expiration (15 minutes).
     */
    @Transactional
    public UserResponse setActive(Long id, boolean active, Long actorId) {
        if (!active && id.equals(actorId)) {
            throw new ConflictException("Vous ne pouvez pas désactiver votre propre compte");
        }
        User user = find(id);
        user.setActive(active);
        if (active) {
            events.updated(user);
        } else {
            refreshTokens.revokeAllForUser(id);
            events.deactivated(user);
        }
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse updateMe(Long userId, UpdateProfileRequest request) {
        User user = find(userId);
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        events.updated(user);
        return UserResponse.from(user);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = find(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Mot de passe actuel incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        refreshTokens.revokeAllForUser(userId);
    }

    /**
     * Republie user.updated pour TOUS les utilisateurs : resynchronise les consommateurs (notification-service)
     * pour les comptes créés avant la mise en place des événements, ou après une perte de données.
     */
    @Transactional
    public int republishAll() {
        List<User> all = users.findAll();
        all.forEach(events::updated);
        return all.size();
    }

    private User find(Long id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("Utilisateur introuvable : " + id));
    }

    private Department resolveDepartment(Long departmentId) {
        if (departmentId == null) {
            return null;
        }
        return departments.findById(departmentId)
                .orElseThrow(() -> new NotFoundException("Département introuvable : " + departmentId));
    }

    private void ensureTechnicianProfile(User user) {
        if (!profiles.existsById(user.getId())) {
            profiles.save(new TechnicianProfile(user));
        }
    }
}
