package com.smartops.userservice.service;

import com.smartops.userservice.domain.Role;
import com.smartops.userservice.domain.TechnicianProfile;
import com.smartops.userservice.domain.User;
import com.smartops.userservice.dto.CreateUserRequest;
import com.smartops.userservice.exception.ConflictException;
import com.smartops.userservice.repository.DepartmentRepository;
import com.smartops.userservice.repository.RefreshTokenRepository;
import com.smartops.userservice.repository.TechnicianProfileRepository;
import com.smartops.userservice.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    UserRepository users;
    @Mock
    DepartmentRepository departments;
    @Mock
    TechnicianProfileRepository profiles;
    @Mock
    RefreshTokenRepository refreshTokens;
    @Mock
    PasswordEncoder passwordEncoder;
    @Mock
    UserEvents events;

    @InjectMocks
    UserService service;

    private CreateUserRequest request(Role role) {
        return new CreateUserRequest("Bob@Example.com", "Bob", "Martin", role, null, "MotDePasse123");
    }

    private User user(long id) {
        User user = new User("bob@example.com", "hash", "Bob", "Martin", Role.EMPLOYEE, null);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    @Test
    void createRejectsDuplicateEmail() {
        when(users.existsByEmailIgnoreCase("bob@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request(Role.EMPLOYEE))).isInstanceOf(ConflictException.class);
        verify(users, never()).save(any(User.class));
        verify(events, never()).created(any(User.class));
    }

    @Test
    void createTechnicianAlsoCreatesProfileAndPublishesUserCreated() {
        when(users.existsByEmailIgnoreCase("bob@example.com")).thenReturn(false);
        when(passwordEncoder.encode("MotDePasse123")).thenReturn("hashed");
        when(users.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 5L);
            return saved;
        });
        when(profiles.existsById(5L)).thenReturn(false);

        service.create(request(Role.TECHNICIAN));

        verify(profiles).save(any(TechnicianProfile.class));
        verify(events).created(any(User.class));
    }

    @Test
    void createEmployeeDoesNotCreateTechnicianProfile() {
        when(users.existsByEmailIgnoreCase("bob@example.com")).thenReturn(false);
        when(passwordEncoder.encode("MotDePasse123")).thenReturn("hashed");
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(request(Role.EMPLOYEE));

        verify(profiles, never()).save(any(TechnicianProfile.class));
        verify(events).created(any(User.class));
    }

    @Test
    void adminCannotDeactivateOwnAccount() {
        assertThatThrownBy(() -> service.setActive(1L, false, 1L)).isInstanceOf(ConflictException.class);
        verify(events, never()).deactivated(any(User.class));
    }

    @Test
    void deactivatingRevokesRefreshTokensAndPublishesUserDeactivated() {
        User user = user(2L);
        when(users.findById(2L)).thenReturn(Optional.of(user));

        service.setActive(2L, false, 1L);

        assertThat(user.isActive()).isFalse();
        verify(refreshTokens).revokeAllForUser(2L);
        verify(events).deactivated(user);
    }

    @Test
    void reactivatingPublishesUserUpdated() {
        User user = user(2L);
        user.setActive(false);
        when(users.findById(2L)).thenReturn(Optional.of(user));

        service.setActive(2L, true, 1L);

        assertThat(user.isActive()).isTrue();
        verify(events).updated(user);
        verify(refreshTokens, never()).revokeAllForUser(2L);
    }

    @Test
    void republishAllEmitsOneEventPerUser() {
        when(users.findAll()).thenReturn(List.of(user(1L), user(2L), user(3L)));

        int count = service.republishAll();

        assertThat(count).isEqualTo(3);
        verify(events, org.mockito.Mockito.times(3)).updated(any(User.class));
    }
}
