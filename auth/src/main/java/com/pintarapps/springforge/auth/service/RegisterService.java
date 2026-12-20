package com.pintarapps.springforge.auth.service;

import com.pintarapps.springforge.auth.entity.Role;
import com.pintarapps.springforge.auth.entity.User;
import com.pintarapps.springforge.auth.model.request.RegisterRequest;
import com.pintarapps.springforge.auth.model.response.UserResponse;
import com.pintarapps.springforge.auth.repository.RoleRepository;
import com.pintarapps.springforge.auth.repository.UserRepository;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
public class RegisterService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public RegisterService(UserRepository userRepository, RoleRepository roleRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserResponse register(@NonNull RegisterRequest request) {
        String username = request.username().trim();
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String password = request.password();

        if (password.getBytes(StandardCharsets.UTF_8).length > 72) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must not exceed 72 bytes.");
        if (userRepository.existsByUsername(username)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Username is already taken.");
        if (userRepository.existsByEmail(email)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered.");

        Role role = roleRepository.findByName("USER").orElseThrow(() -> new IllegalStateException("Default USER role not found."));
        String passwordHash = passwordEncoder.encode(password);

        User savedUser = userRepository.saveAndFlush(new User(username, email, passwordHash, role));
        return new UserResponse(
                savedUser.getId(),
                savedUser.getUsername(),
                savedUser.getEmail(),
                savedUser.getRoles().stream().map(Role::getName).collect(Collectors.toSet()),
                savedUser.isEnabled(),
                savedUser.getCreatedAt()
        );
    }
}
