package ro.studentassist.auth.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ro.studentassist.auth.AuthenticatedUser;
import ro.studentassist.auth.dto.AuthResponse;
import ro.studentassist.auth.exception.InvalidCredentialsException;
import ro.studentassist.auth.exception.UnauthorizedException;
import ro.studentassist.auth.service.AuthService;

@WebMvcTest(AuthController.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @Test
    void register_returnsCreatedAndRejectsInvalidInput() throws Exception {
        AuthenticatedUser user = new AuthenticatedUser(
                "user-1", "ana.pop@stud.ubbcluj.ro", "Ana Pop",
                "fmi", "UBB FMI", "Informatica Romana", "Anul 2", "221");
        when(authService.register(any())).thenReturn(
                new AuthResponse("acc-123", "ref-123", 1000L, 2000L, user));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Ana Pop",
                                  "email": "ana.pop@stud.ubbcluj.ro",
                                  "password": "secret123",
                                  "facultyId": "fmi",
                                  "specialization": "Informatica Romana",
                                  "year": "Anul 2",
                                  "group": "221"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").value("acc-123"))
                .andExpect(jsonPath("$.refreshToken").value("ref-123"))
                .andExpect(jsonPath("$.user.email").value("ana.pop@stud.ubbcluj.ro"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Ana Pop",
                                  "email": "not-an-email",
                                  "password": "123",
                                  "facultyId": "fmi"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void login_returnsOkOrUnauthorized() throws Exception {
        AuthenticatedUser user = new AuthenticatedUser(
                "me", "alex.popescu@stud.ubbcluj.ro", "Alex Popescu",
                "fmi", "UBB FMI", "Informatica Romana", "Anul 3", "231");
        when(authService.login(any()))
                .thenReturn(new AuthResponse("acc-demo", "ref-demo", 1000L, 2000L, user))
                .thenThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "alex.popescu@stud.ubbcluj.ro",
                                  "password": "student123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("acc-demo"))
                .andExpect(jsonPath("$.refreshToken").value("ref-demo"))
                .andExpect(jsonPath("$.user.name").value("Alex Popescu"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "alex.popescu@stud.ubbcluj.ro",
                                  "password": "wrong"
                                }
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refresh_rotatesTokensOrReturnsUnauthorized() throws Exception {
        AuthenticatedUser user = new AuthenticatedUser(
                "me", "alex.popescu@stud.ubbcluj.ro", "Alex Popescu",
                "fmi", "UBB FMI", "Informatica Romana", "Anul 3", "231");
        when(authService.refresh(any()))
                .thenReturn(new AuthResponse("acc-2", "ref-2", 3000L, 4000L, user))
                .thenThrow(new UnauthorizedException("Refresh token invalid"));

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "refreshToken": "ref-1" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("acc-2"))
                .andExpect(jsonPath("$.refreshToken").value("ref-2"));

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "refreshToken": "bad-token" }
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void me_returnsUserWhenAuthenticatedAndUnauthorizedWhenMissing() throws Exception {
        AuthenticatedUser user = new AuthenticatedUser(
                "me", "alex.popescu@stud.ubbcluj.ro", "Alex Popescu",
                "fmi", "UBB FMI", "Informatica Romana", "Anul 3", "231");
        when(authService.requireUser("Bearer acc-demo")).thenReturn(user);
        when(authService.requireUser(null)).thenThrow(new UnauthorizedException("Autentificarea este necesara"));

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer acc-demo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("me"));

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutAndLogoutAll_returnNoContentOrUnauthorized() throws Exception {
        doNothing().when(authService).logout("Bearer acc-demo", "ref-demo");
        doNothing().when(authService).logoutAll("Bearer acc-demo");
        doThrow(new UnauthorizedException("Autentificarea este necesara"))
                .when(authService).logoutAll(null);

        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer acc-demo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "refreshToken": "ref-demo" }
                                """))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/auth/logout-all")
                        .header("Authorization", "Bearer acc-demo"))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/auth/logout-all"))
                .andExpect(status().isUnauthorized());
    }
}
