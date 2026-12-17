package ro.studentassist.spots.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ro.studentassist.auth.AuthContext;
import ro.studentassist.auth.AuthenticatedUser;
import ro.studentassist.spots.dto.CreateSpotCommentRequest;
import ro.studentassist.spots.dto.CreateSpotRequest;
import ro.studentassist.spots.dto.SpotCommentResponse;
import ro.studentassist.spots.dto.SpotResponse;
import ro.studentassist.spots.service.SpotService;

@RestController
@RequestMapping("/api/spots")
@RequiredArgsConstructor
public class SpotController {

    private final SpotService spotService;
    private final AuthContext authContext;

    /** Lists student hangout spots with optional category, search query, sort order, and saved filter. */
    @GetMapping
    public List<SpotResponse> getSpots(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) Boolean savedOnly) {
        return spotService.findAll(category, q, sort, savedOnly);
    }

    /** Returns details and comments for a single spot. */
    @GetMapping("/{id}")
    public SpotResponse getSpot(@PathVariable String id) {
        return spotService.getById(id);
    }

    /** Creates a new student hangout spot recommendation (requires authenticated student). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SpotResponse createSpot(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody CreateSpotRequest request) {
        AuthenticatedUser user = authContext.requireUser(authorization);
        CreateSpotRequest enriched = new CreateSpotRequest(
                request.name(),
                request.category(),
                request.neighborhood(),
                request.address(),
                request.latitude(),
                request.longitude(),
                request.priceLevel(),
                request.description(),
                request.studentTip(),
                request.tags(),
                isBlank(request.recommendedBy()) ? user.name() : request.recommendedBy(),
                isBlank(request.recommendedFaculty()) ? user.facultyLabel() : request.recommendedFaculty());
        return spotService.create(enriched);
    }

    /** Toggles the upvote status of a spot (requires authenticated student). */
    @PostMapping("/{id}/upvote")
    public SpotResponse toggleUpvote(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String id) {
        authContext.requireUser(authorization);
        return spotService.toggleUpvote(id);
    }

    /** Toggles the saved/bookmarked status of a spot (requires authenticated student). */
    @PostMapping("/{id}/save")
    public SpotResponse toggleSave(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String id) {
        authContext.requireUser(authorization);
        return spotService.toggleSave(id);
    }

    /** Adds a comment to a spot (requires authenticated student). */
    @PostMapping("/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public SpotCommentResponse addComment(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String id,
            @Valid @RequestBody CreateSpotCommentRequest request) {
        AuthenticatedUser user = authContext.requireUser(authorization);
        CreateSpotCommentRequest enriched = new CreateSpotCommentRequest(
                isBlank(request.author()) ? user.name() : request.author(),
                isBlank(request.faculty()) ? user.facultyLabel() : request.faculty(),
                request.text());
        return spotService.addComment(id, enriched);
    }

    /** Deletes a spot and its associated comments (requires authenticated student). */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSpot(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String id) {
        authContext.requireUser(authorization);
        spotService.delete(id);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
