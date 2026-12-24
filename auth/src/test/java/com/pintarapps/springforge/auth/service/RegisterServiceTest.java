package com.pintarapps.springforge.auth.service;

import com.pintarapps.springforge.auth.entity.Role;
import com.pintarapps.springforge.auth.entity.User;
import com.pintarapps.springforge.auth.model.request.RegisterRequest;
import com.pintarapps.springforge.auth.model.response.UserResponse;
import com.pintarapps.springforge.auth.repository.RoleRepository;
import com.pintarapps.springforge.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RegisterServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private RegisterService registerService;

    private Role defaultRole;
    private RegisterRequest request;

    @BeforeEach
    void setUp() {
        defaultRole = new Role("USER");
        request = new RegisterRequest("testuser", "test@example.com", "StrongPassword123!");
    }

    @Test
    @DisplayName("Registers user with encoded password and default role")
    void register_shouldCreateUserSuccessfully() {
        when(userRepository.existsByUsername("testuser")).thenReturn(false);
        when(userRepository.existsByEmail("test@example.com")).thenReturn(false);
        when(roleRepository.findByName("USER")).thenReturn(Optional.of(defaultRole));
        when(passwordEncoder.encode(request.password())).thenReturn("encoded-password");

        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(UUID.randomUUID());
            return user;
        });

        UserResponse result = registerService.register(request);

        assertThat(result).isNotNull();
        assertThat(result.username()).isEqualTo("testuser");
        assertThat(result.email()).isEqualTo("test@example.com");
        assertThat(result.roles()).containsExactly("USER");
        assertThat(result.enabled()).isTrue();

        verify(passwordEncoder).encode(request.password());
        verify(userRepository).saveAndFlush(any(User.class));
    }

    @Test
    @DisplayName("Normalizes username and email before registration")
    void register_shouldNormalizeUserData() {
        RegisterRequest normalizedRequest = new RegisterRequest("  TestUser  ", "  TEST@EXAMPLE.COM  ", "StrongPassword123!");

        when(userRepository.existsByUsername("TestUser")).thenReturn(false);
        when(userRepository.existsByEmail("test@example.com")).thenReturn(false);
        when(roleRepository.findByName("USER")).thenReturn(Optional.of(defaultRole));
        when(passwordEncoder.encode(normalizedRequest.password())).thenReturn("encoded-password");

        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse result = registerService.register(normalizedRequest);

        assertThat(result.username()).isEqualTo("TestUser");
        assertThat(result.email()).isEqualTo("test@example.com");
    }

    @Test
    @DisplayName("Rejects registration when username already exists")
    void register_shouldThrowConflictWhenUsernameExists() {
        when(userRepository.existsByUsername("testuser")).thenReturn(true);

        assertThatThrownBy(() -> registerService.register(request)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("409 CONFLICT");

        verify(userRepository, never()).saveAndFlush(any(User.class));
        verify(passwordEncoder, never()).encode(anyString());
    }

    @Test
    @DisplayName("Rejects registration when email already exists")
    void register_shouldThrowConflictWhenEmailExists() {
        when(userRepository.existsByUsername("testuser")).thenReturn(false);
        when(userRepository.existsByEmail("test@example.com")).thenReturn(true);

        assertThatThrownBy(() -> registerService.register(request)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("409 CONFLICT");

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    @DisplayName("Rejects password exceeding 72 bytes")
    void register_shouldRejectPasswordExceeding72Bytes() {
        RegisterRequest invalidRequest = new RegisterRequest("testuser", "test@example.com", "a".repeat(73));

        assertThatThrownBy(() -> registerService.register(invalidRequest)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("400 BAD_REQUEST");

        verify(userRepository, never()).saveAndFlush(any(User.class));
        verify(passwordEncoder, never()).encode(anyString());
    }

    @Test
    @DisplayName("Fails when default USER role does not exist")
    void register_shouldThrowExceptionWhenDefaultRoleIsMissing() {
        when(userRepository.existsByUsername("testuser")).thenReturn(false);
        when(userRepository.existsByEmail("test@example.com")).thenReturn(false);
        when(roleRepository.findByName("USER")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> registerService.register(request)).isInstanceOf(IllegalStateException.class).hasMessageContaining("Default USER role not found");

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }
}
