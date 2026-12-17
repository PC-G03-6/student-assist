package ro.studentassist.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import ro.studentassist.auth.dto.AuthResponse;
import ro.studentassist.auth.dto.LoginRequest;
import ro.studentassist.auth.dto.RefreshRequest;
import ro.studentassist.auth.dto.RegisterRequest;
import ro.studentassist.auth.exception.EmailAlreadyExistsException;
import ro.studentassist.auth.exception.InvalidCredentialsException;
import ro.studentassist.auth.exception.UnauthorizedException;
import ro.studentassist.auth.seed.AuthSeeder;
import ro.studentassist.auth.service.AuthService;

@SpringBootTest(properties = {
        "tranzy.base-url=https://api.tranzy.ai/v1/opendata",
        "tranzy.api-key=test-key",
        "tranzy.api-key-header=X-API-KEY",
        "tranzy.agency-id=2",
        "tranzy.vehicles-cache-ttl=20s",
        "tranzy.static-cache-ttl=30m",
        "gtfs.feed-url=https://external.gtfs.ro/cluj/CLUJ.zip",
        "gtfs.cache-ttl=24h",
        "gtfs.simplify-tolerance-meters=5.0",
        "gtfs.preload-on-startup=false"
})
class AuthIntegrationTest {

    @Autowired
    private AuthService authService;

    @Test
    void demoAccountCanLoginAndInvalidPasswordIsRejected() {
        AuthResponse response = authService.login(new LoginRequest(AuthSeeder.DEMO_EMAIL, "student123"));
        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.refreshToken()).isNotBlank();
        assertThat(response.accessTokenExpiresAt()).isGreaterThan(System.currentTimeMillis());
        assertThat(response.refreshTokenExpiresAt()).isGreaterThan(response.accessTokenExpiresAt());
        assertThat(response.user().userId()).isEqualTo("me");
        assertThat(response.user().facultyId()).isEqualTo("fmi");

        AuthenticatedUser resolved = authService.requireUser("Bearer " + response.accessToken());
        assertThat(resolved.email()).isEqualTo(AuthSeeder.DEMO_EMAIL);

        assertThatThrownBy(() -> authService.login(new LoginRequest(AuthSeeder.DEMO_EMAIL, "gresita")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void refreshRotatesTokensAndDetectsReuseAttack() {
        AuthResponse login = authService.login(new LoginRequest(AuthSeeder.DEMO_EMAIL, "student123"));
        AuthResponse rotated = authService.refresh(new RefreshRequest(login.refreshToken()));

        assertThat(rotated.accessToken()).isNotEqualTo(login.accessToken());
        assertThat(rotated.refreshToken()).isNotEqualTo(login.refreshToken());

        // Old access token was invalidated on rotation; new access token works
        assertThatThrownBy(() -> authService.requireUser("Bearer " + login.accessToken()))
                .isInstanceOf(UnauthorizedException.class);
        assertThat(authService.requireUser("Bearer " + rotated.accessToken()).userId()).isEqualTo("me");

        // Replaying the already-rotated refresh token must fail AND revoke the whole token family
        assertThatThrownBy(() -> authService.refresh(new RefreshRequest(login.refreshToken())))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authService.requireUser("Bearer " + rotated.accessToken()))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authService.refresh(new RefreshRequest(rotated.refreshToken())))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void registerLogoutAndLogoutAllManageSessionsCleanly() {
        String email = "nou.student+" + System.currentTimeMillis() + "@stud.ubbcluj.ro";
        AuthResponse registered = authService.register(new RegisterRequest(
                "Maria Ionescu",
                email,
                "parola123",
                "fsega",
                "Informatica Economica",
                "Anul 2",
                "IE-2"));

        assertThat(registered.accessToken()).isNotBlank();
        assertThat(registered.refreshToken()).isNotBlank();
        assertThat(registered.user().facultyLabel()).isEqualTo("UBB FSEGA");
        assertThat(authService.requireUser("Bearer " + registered.accessToken()).name())
                .isEqualTo("Maria Ionescu");

        // Duplicate email must fail with 409 conflict exception
        assertThatThrownBy(() -> authService.register(new RegisterRequest(
                "Maria Ionescu",
                email.toUpperCase(),
                "parola123",
                "fsega",
                null,
                null,
                null)))
                .isInstanceOf(EmailAlreadyExistsException.class);

        // Logout invalidates both access and refresh tokens for that session
        authService.logout("Bearer " + registered.accessToken(), registered.refreshToken());
        assertThatThrownBy(() -> authService.requireUser("Bearer " + registered.accessToken()))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authService.refresh(new RefreshRequest(registered.refreshToken())))
                .isInstanceOf(UnauthorizedException.class);

        // Logout-all revokes multiple active sessions across devices
        AuthResponse session1 = authService.login(new LoginRequest(email, "parola123"));
        AuthResponse session2 = authService.login(new LoginRequest(email, "parola123"));
        authService.logoutAll("Bearer " + session1.accessToken());

        assertThatThrownBy(() -> authService.requireUser("Bearer " + session1.accessToken()))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authService.requireUser("Bearer " + session2.accessToken()))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authService.refresh(new RefreshRequest(session2.refreshToken())))
                .isInstanceOf(UnauthorizedException.class);
    }
}
