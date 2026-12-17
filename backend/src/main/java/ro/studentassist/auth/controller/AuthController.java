package ro.studentassist.auth.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ro.studentassist.auth.AuthenticatedUser;
import ro.studentassist.auth.dto.AuthResponse;
import ro.studentassist.auth.dto.LoginRequest;
import ro.studentassist.auth.dto.LogoutRequest;
import ro.studentassist.auth.dto.RefreshRequest;
import ro.studentassist.auth.dto.RegisterRequest;
import ro.studentassist.auth.service.AuthService;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /** Registers a new student account and returns an access + refresh token pair. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    /** Logs in an existing student account and returns an access + refresh token pair. */
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    /** Rotates a valid refresh token and returns a fresh access + refresh token pair. */
    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request);
    }

    /** Logs out the current session by invalidating both access and refresh tokens. */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody(required = false) LogoutRequest request) {
        authService.logout(authorization, request != null ? request.refreshToken() : null);
    }

    /** Logs out across all devices by revoking all active sessions for the user. */
    @PostMapping("/logout-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logoutAll(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        authService.logoutAll(authorization);
    }

    /** Returns the currently authenticated student from the Bearer access token. */
    @GetMapping("/me")
    public AuthenticatedUser me(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        return authService.requireUser(authorization);
    }
}
