package com.restaurant.web;

import com.restaurant.domain.StaffUser;
import com.restaurant.dto.ApiDtos.LoginRequest;
import com.restaurant.dto.ApiDtos.LoginResponse;
import com.restaurant.repository.StaffUserRepository;
import com.restaurant.service.JwtService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final StaffUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthController(StaffUserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        StaffUser user = users.findByUsernameIgnoreCase(request.username().trim()).orElse(null);
        if (user == null || !user.isEnabled() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Invalid username or password"));
        }
        user.markLogin();
        users.save(user);
        return ResponseEntity.ok(new LoginResponse(jwtService.createToken(user), user.getUsername(),
                user.getRole().name(), user.getLastLoginAt()));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Unauthorized"));
        StaffUser user = users.findByUsernameIgnoreCase(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("Authenticated staff account was not found"));
        return ResponseEntity.ok(new LoginResponse(null, user.getUsername(), user.getRole().name(), user.getLastLoginAt()));
    }
}
