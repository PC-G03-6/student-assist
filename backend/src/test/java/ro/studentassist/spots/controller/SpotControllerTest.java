package ro.studentassist.spots.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import ro.studentassist.spots.dto.SpotCommentResponse;
import ro.studentassist.spots.dto.SpotResponse;
import ro.studentassist.spots.exception.SpotNotFoundException;
import ro.studentassist.spots.service.SpotService;

@WebMvcTest(SpotController.class)
class SpotControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SpotService spotService;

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
    void getSpots_returnsListWithFilterParams() throws Exception {
        SpotResponse spot = sampleSpot("spot-1", "Meron Horea", 42, false);
        when(spotService.findAll("cafe", "horea", "popular", null)).thenReturn(List.of(spot));

        mockMvc.perform(get("/api/spots")
                        .param("category", "cafe")
                        .param("q", "horea")
                        .param("sort", "popular"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("spot-1"))
                .andExpect(jsonPath("$[0].name").value("Meron Horea"))
                .andExpect(jsonPath("$[0].upvotes").value(42));
    }

    @Test
    void createSpot_returnsCreatedOnValidPayload() throws Exception {
        SpotResponse created = sampleSpot("spot-new", "Tucano Coffee", 1, true);
        when(spotService.create(any())).thenReturn(created);

        String body = """
                {
                  "name": "Tucano Coffee",
                  "category": "cafe",
                  "neighborhood": "Centru",
                  "address": "Str. Eroilor 12",
                  "latitude": 46.7695,
                  "longitude": 23.5915,
                  "priceLevel": "$$",
                  "description": "Loc fain pentru invatat si cafea.",
                  "studentTip": "Wi-Fi rapid la etaj",
                  "tags": ["Wi-Fi bun", "Bun de studiu"],
                  "recommendedBy": "Alex P.",
                  "recommendedFaculty": "UBB FMI"
                }
                """;

        mockMvc.perform(post("/api/spots")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("spot-new"))
                .andExpect(jsonPath("$.name").value("Tucano Coffee"));
    }

    @Test
    void createSpot_returnsBadRequestWhenMissingRequiredFields() throws Exception {
        String invalidBody = """
                {
                  "name": "",
                  "category": "cafe",
                  "neighborhood": "Centru",
                  "address": "",
                  "latitude": 46.7695,
                  "longitude": 23.5915,
                  "priceLevel": "$$",
                  "description": ""
                }
                """;

        mockMvc.perform(post("/api/spots")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest());
    }

    @Test
    void toggleUpvote_returnsUpdatedSpot() throws Exception {
        SpotResponse updated = sampleSpot("spot-1", "Meron Horea", 43, true);
        when(spotService.toggleUpvote("spot-1")).thenReturn(updated);

        mockMvc.perform(post("/api/spots/spot-1/upvote"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.upvotes").value(43))
                .andExpect(jsonPath("$.upvotedByMe").value(true));
    }

    @Test
    void getSpot_returnsNotFoundWhenMissing() throws Exception {
        when(spotService.getById("missing")).thenThrow(new SpotNotFoundException("missing"));

        mockMvc.perform(get("/api/spots/missing"))
                .andExpect(status().isNotFound());
    }

    @Test
    void addComment_returnsCreatedAndRejectsBlankText() throws Exception {
        SpotCommentResponse comment = new SpotCommentResponse(
                "c-1", "Alex P.", "UBB FMI", "Super cafea!", "2026-12-15");
        when(spotService.addComment(eq("spot-1"), any())).thenReturn(comment);

        mockMvc.perform(post("/api/spots/spot-1/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "author": "Alex P.",
                                  "faculty": "UBB FMI",
                                  "text": "Super cafea!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("c-1"))
                .andExpect(jsonPath("$.text").value("Super cafea!"));

        mockMvc.perform(post("/api/spots/spot-1/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "author": "Alex P.",
                                  "text": "   "
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createSpot_returnsUnauthorizedWhenNotLoggedIn() throws Exception {
        when(authContext.requireUser(null))
                .thenThrow(new UnauthorizedException("Autentificarea este necesara"));

        mockMvc.perform(post("/api/spots")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Tucano Coffee",
                                  "category": "cafe",
                                  "neighborhood": "Centru",
                                  "address": "Str. Eroilor 12",
                                  "latitude": 46.7695,
                                  "longitude": 23.5915,
                                  "priceLevel": "$$",
                                  "description": "Loc fain pentru invatat."
                                }
                                """))
                .andExpect(status().isUnauthorized());
    }

    private static SpotResponse sampleSpot(String id, String name, int upvotes, boolean upvotedByMe) {
        return new SpotResponse(
                id,
                name,
                "cafe",
                "Cafenea",
                "Centru",
                "Str. Horea 5",
                46.77481,
                23.5873,
                "$$",
                "Cafenea buna de studiu",
                "10% reducere student",
                List.of("Wi-Fi bun"),
                "Ioana M.",
                "UBB FMI",
                "2026-12-09",
                upvotes,
                upvotedByMe,
                false,
                List.of());
    }
}
