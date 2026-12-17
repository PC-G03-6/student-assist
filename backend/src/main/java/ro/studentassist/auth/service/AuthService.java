package ro.studentassist.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ro.studentassist.auth.AuthContext;
import ro.studentassist.auth.AuthenticatedUser;
import ro.studentassist.auth.dto.AuthResponse;
import ro.studentassist.auth.dto.LoginRequest;
import ro.studentassist.auth.dto.RefreshRequest;
import ro.studentassist.auth.dto.RegisterRequest;
import ro.studentassist.auth.exception.EmailAlreadyExistsException;
import ro.studentassist.auth.exception.InvalidCredentialsException;
import ro.studentassist.auth.exception.UnauthorizedException;
import ro.studentassist.auth.model.AuthSession;
import ro.studentassist.auth.model.RefreshToken;
import ro.studentassist.auth.model.UserAccount;
import ro.studentassist.auth.repository.AuthSessionRepository;
import ro.studentassist.auth.repository.RefreshTokenRepository;
import ro.studentassist.auth.repository.UserAccountRepository;

@Service
@RequiredArgsConstructor
public class AuthService implements AuthContext {

    public static final long ACCESS_TOKEN_TTL_MS = Duration.ofMinutes(15).toMillis();
    public static final long REFRESH_TOKEN_TTL_MS = Duration.ofDays(30).toMillis();

    private static final Map<String, String> FACULTY_LABELS = Map.of(
            "fmi", "UBB FMI",
            "fsega", "UBB FSEGA",
            "drept", "UBB Drept");

    private final UserAccountRepository userAccountRepository;
    private final AuthSessionRepository authSessionRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordHasher passwordHasher;
    private final SecureRandom secureRandom = new SecureRandom();

    /** Registers a new student account, issues an access + refresh token pair, and returns AuthResponse. */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userAccountRepository.existsByEmailIgnoreCase(email)) {
            throw new EmailAlreadyExistsException(email);
        }

        String facultyId = request.facultyId().trim().toLowerCase(Locale.ROOT);
        String facultyLabel = FACULTY_LABELS.getOrDefault(facultyId, "UBB");
        String specialization = isBlank(request.specialization())
                ? "Informatica"
                : request.specialization().trim();
        String year = isBlank(request.year()) ? "Anul 1" : request.year().trim();
        String group = isBlank(request.group()) ? "211" : request.group().trim();

        UserAccount account = UserAccount.builder()
                .id("user-" + UUID.randomUUID())
                .email(email)
                .passwordHash(passwordHasher.hash(request.password()))
                .name(request.name().trim())
                .facultyId(facultyId)
                .facultyLabel(facultyLabel)
                .specialization(specialization)
                .year(year)
                .groupCode(group)
                .createdAt(LocalDate.now().toString())
                .build();

        UserAccount saved = userAccountRepository.save(account);
        return issueTokenPair(saved, UUID.randomUUID().toString());
    }

    /** Authenticates an existing account by email and password and issues an access + refresh token pair. */
    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        UserAccount account = userAccountRepository.findByEmailIgnoreCase(email)
                .orElseThrow(InvalidCredentialsException::new);

        if (!passwordHasher.matches(request.password(), account.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }

        return issueTokenPair(account, UUID.randomUUID().toString());
    }

    /**
     * Rotates a valid refresh token into a new access + refresh token pair.
     * If a revoked refresh token is replayed, revokes the entire session family.
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthResponse refresh(RefreshRequest request) {
        String rawToken = request.refreshToken().trim();
        String tokenHash = sha256Base64Url(rawToken);
        RefreshToken existing = refreshTokenRepository.findById(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("Refresh token invalid"));

        if (existing.isRevoked()) {
            revokeFamily(existing.getFamilyId());
            throw new UnauthorizedException(
                    "Sesiune revocata din motive de securitate. Te rugam sa te autentifici din nou.");
        }

        long now = System.currentTimeMillis();
        if (existing.getExpiresAtEpochMs() <= now) {
            existing.setRevoked(true);
            refreshTokenRepository.save(existing);
            deleteSessionIfPresent(existing.getAccessToken());
            throw new UnauthorizedException("Sesiunea a expirat. Te rugam sa te autentifici din nou.");
        }

        UserAccount account = userAccountRepository.findById(existing.getUserId())
                .orElseThrow(() -> new UnauthorizedException("Contul nu mai exista"));

        existing.setRevoked(true);
        refreshTokenRepository.save(existing);
        deleteSessionIfPresent(existing.getAccessToken());

        return issueTokenPair(account, existing.getFamilyId());
    }

    /** Logs out the current session (invalidates Bearer access token and refresh token family). */
    @Transactional
    public void logout(String authorizationHeader, String rawRefreshToken) {
        extractBearerToken(authorizationHeader).ifPresent(this::deleteSessionIfPresent);
        if (!isBlank(rawRefreshToken)) {
            String tokenHash = sha256Base64Url(rawRefreshToken.trim());
            refreshTokenRepository.findById(tokenHash)
                    .ifPresent(rt -> revokeFamily(rt.getFamilyId()));
        }
    }

    /** Logs out the user across all devices by revoking all refresh tokens and access sessions. */
    @Transactional
    public void logoutAll(String authorizationHeader) {
        AuthenticatedUser user = requireUser(authorizationHeader);
        List<RefreshToken> tokens = refreshTokenRepository.findByUserId(user.userId());
        tokens.forEach(t -> t.setRevoked(true));
        refreshTokenRepository.saveAll(tokens);
        authSessionRepository.deleteByUserId(user.userId());
    }

    @Override
    public Optional<AuthenticatedUser> resolveUser(String authorizationHeader) {
        Optional<String> tokenOpt = extractBearerToken(authorizationHeader);
        if (tokenOpt.isEmpty()) {
            return Optional.empty();
        }
        String token = tokenOpt.get();
        Optional<AuthSession> sessionOpt = authSessionRepository.findById(token);
        if (sessionOpt.isEmpty()) {
            return Optional.empty();
        }
        AuthSession session = sessionOpt.get();
        if (session.getExpiresAtEpochMs() <= System.currentTimeMillis()) {
            authSessionRepository.deleteById(token);
            return Optional.empty();
        }
        return userAccountRepository.findById(session.getUserId())
                .map(AuthService::toAuthenticatedUser);
    }

    @Override
    public AuthenticatedUser requireUser(String authorizationHeader) {
        return resolveUser(authorizationHeader)
                .orElseThrow(() -> new UnauthorizedException("Autentificarea este necesara"));
    }

    @Override
    public List<AuthenticatedUser> listAllUsers() {
        return userAccountRepository.findAll().stream()
                .map(AuthService::toAuthenticatedUser)
                .toList();
    }

    @Override
    public void syncUserIdentity(
            String userId,
            String name,
            String facultyId,
            String facultyLabel,
            String specialization,
            String year,
            String group) {
        if (isBlank(userId)) {
            return;
        }
        userAccountRepository.findById(userId).ifPresent(account -> {
            if (!isBlank(name)) {
                account.setName(name.trim());
            }
            if (!isBlank(facultyId)) {
                account.setFacultyId(facultyId.trim().toLowerCase(Locale.ROOT));
            }
            if (!isBlank(facultyLabel)) {
                account.setFacultyLabel(facultyLabel.trim());
            }
            if (!isBlank(specialization)) {
                account.setSpecialization(specialization.trim());
            }
            if (!isBlank(year)) {
                account.setYear(year.trim());
            }
            if (!isBlank(group)) {
                account.setGroupCode(group.trim());
            }
            userAccountRepository.save(account);
        });
    }

    private AuthResponse issueTokenPair(UserAccount account, String familyId) {
        long now = System.currentTimeMillis();
        authSessionRepository.deleteByExpiresAtEpochMsLessThan(now);
        refreshTokenRepository.deleteByExpiresAtEpochMsLessThan(now);

        String accessToken = randomToken();
        long accessExpiresAt = now + ACCESS_TOKEN_TTL_MS;
        AuthSession session = AuthSession.builder()
                .token(accessToken)
                .userId(account.getId())
                .expiresAtEpochMs(accessExpiresAt)
                .build();
        authSessionRepository.save(session);

        String rawRefreshToken = randomToken();
        long refreshExpiresAt = now + REFRESH_TOKEN_TTL_MS;
        RefreshToken refreshEntity = RefreshToken.builder()
                .tokenHash(sha256Base64Url(rawRefreshToken))
                .userId(account.getId())
                .familyId(familyId)
                .accessToken(accessToken)
                .expiresAtEpochMs(refreshExpiresAt)
                .revoked(false)
                .build();
        refreshTokenRepository.save(refreshEntity);

        return new AuthResponse(
                accessToken,
                rawRefreshToken,
                accessExpiresAt,
                refreshExpiresAt,
                toAuthenticatedUser(account));
    }

    private void revokeFamily(String familyId) {
        List<RefreshToken> familyTokens = refreshTokenRepository.findByFamilyId(familyId);
        for (RefreshToken token : familyTokens) {
            token.setRevoked(true);
            deleteSessionIfPresent(token.getAccessToken());
        }
        refreshTokenRepository.saveAll(familyTokens);
    }

    private void deleteSessionIfPresent(String accessToken) {
        if (!isBlank(accessToken) && authSessionRepository.existsById(accessToken)) {
            authSessionRepository.deleteById(accessToken);
        }
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256Base64Url(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static Optional<String> extractBearerToken(String authorizationHeader) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            return Optional.empty();
        }
        String trimmed = authorizationHeader.trim();
        if (trimmed.length() <= 7 || !trimmed.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return Optional.empty();
        }
        String token = trimmed.substring(7).trim();
        return token.isEmpty() ? Optional.empty() : Optional.of(token);
    }

    private static AuthenticatedUser toAuthenticatedUser(UserAccount account) {
        return new AuthenticatedUser(
                account.getId(),
                account.getEmail(),
                account.getName(),
                account.getFacultyId(),
                account.getFacultyLabel(),
                account.getSpecialization(),
                account.getYear(),
                account.getGroupCode());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
