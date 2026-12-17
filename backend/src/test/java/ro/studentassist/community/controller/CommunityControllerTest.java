package ro.studentassist.community.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ro.studentassist.auth.AuthContext;
import ro.studentassist.auth.AuthenticatedUser;
import ro.studentassist.auth.exception.UnauthorizedException;
import ro.studentassist.community.dto.DirectMessageResponse;
import ro.studentassist.community.dto.StudentPeerResponse;
import ro.studentassist.community.dto.StudentProfileResponse;
import ro.studentassist.community.exception.InvalidConnectionStateException;
import ro.studentassist.community.service.CommunityService;

@WebMvcTest(CommunityController.class)
class CommunityControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CommunityService communityService;

    @MockitoBean
    private AuthContext authContext;

    @BeforeEach
    void stubAuth() {
        AuthenticatedUser demoUser = new AuthenticatedUser(
                "me", "alex.popescu@stud.ubbcluj.ro", "Alex Popescu",
                "fmi", "UBB FMI", "Informatica Romana", "Anul 3", "231");
        when(authContext.requireUser(any())).thenReturn(demoUser);
    }

    @Test
    void getProfile_returnsCurrentStudentProfile() throws Exception {
        StudentProfileResponse profile = new StudentProfileResponse(
                "Alex Popescu",
                "fmi",
                "UBB FMI",
                "Informatica Romana",
                "Anul 3",
                "231",
                "Bio test",
                "Proiecte & Hackathon",
                List.of("Coding", "Cafea"),
                8);
        when(communityService.getMyProfile(any())).thenReturn(profile);

        mockMvc.perform(get("/api/community/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alex Popescu"))
                .andExpect(jsonPath("$.facultyId").value("fmi"))
                .andExpect(jsonPath("$.compatiblePeersCount").value(8));
    }

    @Test
    void getProfile_returnsUnauthorizedWhenNotLoggedIn() throws Exception {
        when(authContext.requireUser(null))
                .thenThrow(new UnauthorizedException("Autentificarea este necesara"));

        mockMvc.perform(get("/api/community/profile"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void updateProfile_rejectsEmptyInterests() throws Exception {
        String invalidBody = """
                {
                  "name": "Alex Popescu",
                  "facultyId": "fmi",
                  "specialization": "Informatica Romana",
                  "year": "Anul 3",
                  "lookingFor": "Coleg de studiu",
                  "interests": []
                }
                """;

        mockMvc.perform(put("/api/community/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest());
    }

    @Test
    void discoverPeers_returnsFilteredList() throws Exception {
        StudentPeerResponse peer = new StudentPeerResponse(
                "peer-1", "Ioana Muresan", "IM", "#eff6ff", "#1d4ed8",
                "fmi", "UBB FMI", "Informatica Romana", "Anul 3",
                "Bio", "Coleg de studiu",
                List.of("Coding", "Cafea"), List.of("Coding", "Cafea"),
                12, "Meron Horea", "connected");
        when(communityService.discoverPeers(any(), eq("fmi"), eq("Coding"))).thenReturn(List.of(peer));

        mockMvc.perform(get("/api/community/peers")
                        .param("faculty", "fmi")
                        .param("interest", "Coding"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("peer-1"))
                .andExpect(jsonPath("$[0].matchScore").value(12));
    }

    @Test
    void sendConnectionRequest_returnsUpdatedPeer() throws Exception {
        StudentPeerResponse pending = new StudentPeerResponse(
                "peer-6", "Andrei Lazar", "AL", "#fffbeb", "#b45309",
                "fsega", "UBB FSEGA", "Marketing", "Anul 3",
                "Bio", "Proiecte & Hackathon",
                List.of("Startups"), List.of(),
                0, "Yolka", "pending");
        when(communityService.sendConnectionRequest(any(), eq("peer-6"))).thenReturn(pending);

        mockMvc.perform(post("/api/community/peers/peer-6/connect"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("pending"));
    }

    @Test
    void sendMessage_returnsCreatedOrConflictWhenNotConnected() throws Exception {
        DirectMessageResponse created = new DirectMessageResponse("m-1", "me", "Salut!", "12:00");
        when(communityService.sendMessage(any(), eq("peer-1"), any())).thenReturn(created);
        when(communityService.sendMessage(any(), eq("peer-6"), any()))
                .thenThrow(new InvalidConnectionStateException("Not connected"));

        mockMvc.perform(post("/api/community/peers/peer-1/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "text": "Salut!" }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.text").value("Salut!"));

        mockMvc.perform(post("/api/community/peers/peer-6/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "text": "Salut!" }
                                """))
                .andExpect(status().isConflict());
    }
}
