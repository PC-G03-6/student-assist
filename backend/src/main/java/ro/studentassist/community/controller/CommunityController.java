package ro.studentassist.community.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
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
import ro.studentassist.community.dto.ConnectionsSummaryResponse;
import ro.studentassist.community.dto.DirectMessageResponse;
import ro.studentassist.community.dto.SendMessageRequest;
import ro.studentassist.community.dto.StudentPeerResponse;
import ro.studentassist.community.dto.StudentProfileResponse;
import ro.studentassist.community.dto.UpdateStudentProfileRequest;
import ro.studentassist.community.service.CommunityService;

@RestController
@RequestMapping("/api/community")
@RequiredArgsConstructor
public class CommunityController {

    private final CommunityService communityService;
    private final AuthContext authContext;

    /** Returns the current student's profile and compatible peers count. */
    @GetMapping("/profile")
    public StudentProfileResponse getProfile(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        AuthenticatedUser user = authContext.requireUser(authorization);
        return communityService.getMyProfile(user);
    }

    /** Updates the current student's profile and interests. */
    @PutMapping("/profile")
    public StudentProfileResponse updateProfile(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody UpdateStudentProfileRequest request) {
        AuthenticatedUser user = authContext.requireUser(authorization);
        return communityService.updateMyProfile(user, request);
    }

    /** Discovers UBB student peers filtered by faculty and interest, ranked by compatibility. */
    @GetMapping("/peers")
    public List<StudentPeerResponse> discoverPeers(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String faculty,
            @RequestParam(required = false) String interest) {
        AuthenticatedUser user = authContext.requireUser(authorization);
        return communityService.discoverPeers(user, faculty, interest);
    }

    /** Returns incoming requests, active connections, and sent pending requests. */
    @GetMapping("/connections")
    public ConnectionsSummaryResponse getConnections(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        AuthenticatedUser user = authContext.requireUser(authorization);
        return communityService.getConnections(user);
    }

    /** Sends a connection request to a peer. */
    @PostMapping("/peers/{id}/connect")
    public StudentPeerResponse sendConnectionRequest(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String id) {
        AuthenticatedUser user = authContext.requireUser(authorization);
        return communityService.sendConnectionRequest(user, id);
    }

    /** Accepts an incoming connection request from a peer. */
    @PostMapping("/peers/{id}/accept")
    public StudentPeerResponse acceptIncomingRequest(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String id) {
        AuthenticatedUser user = authContext.requireUser(authorization);
        return communityService.acceptIncomingRequest(user, id);
    }

    /** Declines, cancels, or removes a connection with a peer. */
    @DeleteMapping("/peers/{id}/connection")
    public StudentPeerResponse removeConnection(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String id) {
        AuthenticatedUser user = authContext.requireUser(authorization);
        return communityService.removeOrDeclineConnection(user, id);
    }

    /** Lists chronological messages exchanged with a peer. */
    @GetMapping("/peers/{id}/messages")
    public List<DirectMessageResponse> getMessages(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String id) {
        AuthenticatedUser user = authContext.requireUser(authorization);
        return communityService.getMessages(user, id);
    }

    /** Sends a new direct message to a connected peer. */
    @PostMapping("/peers/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public DirectMessageResponse sendMessage(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String id,
            @Valid @RequestBody SendMessageRequest request) {
        AuthenticatedUser user = authContext.requireUser(authorization);
        return communityService.sendMessage(user, id, request);
    }
}
