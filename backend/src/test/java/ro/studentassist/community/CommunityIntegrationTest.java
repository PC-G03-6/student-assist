package ro.studentassist.community;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import ro.studentassist.auth.AuthenticatedUser;
import ro.studentassist.auth.dto.AuthResponse;
import ro.studentassist.auth.dto.RegisterRequest;
import ro.studentassist.auth.service.AuthService;
import ro.studentassist.community.dto.ConnectionsSummaryResponse;
import ro.studentassist.community.dto.DirectMessageResponse;
import ro.studentassist.community.dto.SendMessageRequest;
import ro.studentassist.community.dto.StudentPeerResponse;
import ro.studentassist.community.dto.StudentProfileResponse;
import ro.studentassist.community.dto.UpdateStudentProfileRequest;
import ro.studentassist.community.exception.InvalidConnectionStateException;
import ro.studentassist.community.model.StudentConnection;
import ro.studentassist.community.repository.StudentConnectionRepository;
import ro.studentassist.community.repository.StudentProfileRepository;
import ro.studentassist.community.service.CommunityService;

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
class CommunityIntegrationTest {

    @Autowired
    private CommunityService communityService;

    @Autowired
    private AuthService authService;

    @Autowired
    private StudentConnectionRepository connectionRepository;

    @Autowired
    private StudentProfileRepository profileRepository;

    private static final AuthenticatedUser DEMO_USER = new AuthenticatedUser(
            "me",
            "alex.popescu@stud.ubbcluj.ro",
            "Alex Popescu",
            "fmi",
            "UBB FMI",
            "Informatica Romana",
            "Anul 3",
            "231");

    @Test
    void seededProfileAndDiscoveryRankingWork() {
        StudentProfileResponse profile = communityService.getMyProfile(DEMO_USER);
        assertThat(profile.name()).isEqualTo("Alex Popescu");
        assertThat(profile.facultyId()).isEqualTo("fmi");
        assertThat(profile.compatiblePeersCount()).isGreaterThan(0);

        List<StudentPeerResponse> peers = communityService.discoverPeers(DEMO_USER, "all", "all");
        assertThat(peers).hasSizeGreaterThanOrEqualTo(10);
        // Ranked by matchScore descending (FMI peers with common interests appear first)
        assertThat(peers.get(0).matchScore()).isGreaterThanOrEqualTo(peers.get(peers.size() - 1).matchScore());
        assertThat(peers.get(0).facultyId()).isEqualTo("fmi");

        List<StudentPeerResponse> fsegaCoding = communityService.discoverPeers(DEMO_USER, "fsega", null);
        assertThat(fsegaCoding).isNotEmpty();
        assertThat(fsegaCoding).allMatch(p -> "fsega".equals(p.facultyId()));
    }

    @Test
    void connectionTransitionsAndMessagingWorkEndToEnd() {
        ConnectionsSummaryResponse initial = communityService.getConnections(DEMO_USER);
        assertThat(initial.incoming()).extracting(StudentPeerResponse::id).contains("peer-3", "peer-4");
        assertThat(initial.connected()).extracting(StudentPeerResponse::id).contains("peer-1", "peer-2");

        // Sending message to disconnected peer-6 fails with 409 conflict
        assertThatThrownBy(() -> communityService.sendMessage(DEMO_USER, "peer-6", new SendMessageRequest("Hei!")))
                .isInstanceOf(InvalidConnectionStateException.class);

        // Send connection request NONE -> PENDING, then reset back to NONE
        StudentPeerResponse pending = communityService.sendConnectionRequest(DEMO_USER, "peer-6");
        assertThat(pending.status()).isEqualTo("pending");
        StudentPeerResponse reset = communityService.removeOrDeclineConnection(DEMO_USER, "peer-6");
        assertThat(reset.status()).isEqualTo("none");

        // Accept incoming request peer-3 -> CONNECTED and verify welcome message is created
        StudentPeerResponse accepted = communityService.acceptIncomingRequest(DEMO_USER, "peer-3");
        assertThat(accepted.status()).isEqualTo("connected");
        List<DirectMessageResponse> peer3Messages = communityService.getMessages(DEMO_USER, "peer-3");
        assertThat(peer3Messages).isNotEmpty();

        DirectMessageResponse sent = communityService.sendMessage(
                DEMO_USER, "peer-3", new SendMessageRequest("Ne vedem la cafea?"));
        assertThat(sent.sender()).isEqualTo("me");
        assertThat(sent.text()).isEqualTo("Ne vedem la cafea?");
    }

    @Test
    void updateProfileRecalculatesCompatibilityAndSupportsNewUsers() {
        StudentProfileResponse updated = communityService.updateMyProfile(DEMO_USER, new UpdateStudentProfileRequest(
                "Alex Popescu",
                "fsega",
                null,
                "Informatica Economica",
                "Anul 3",
                "IE-2",
                "Bio actualizat",
                "Coleg de studiu",
                List.of("Startups", "Cafea")));

        assertThat(updated.facultyLabel()).isEqualTo("UBB FSEGA");
        assertThat(updated.interests()).containsExactly("Startups", "Cafea");

        List<StudentPeerResponse> mine = communityService.discoverPeers(DEMO_USER, "mine", null);
        assertThat(mine).allMatch(p -> "fsega".equals(p.facultyId()));

        // Restore default FMI profile so other assertions remain deterministic
        communityService.updateMyProfile(DEMO_USER, new UpdateStudentProfileRequest(
                "Alex Popescu",
                "fmi",
                "UBB FMI",
                "Informatica Romana",
                "Anul 3",
                "231",
                "Student in anul 3 la FMI",
                "Proiecte & Hackathon",
                List.of("Coding", "Cafea", "Board games", "Drumetii")));

        AuthenticatedUser newUser = new AuthenticatedUser(
                "user-custom-1", "test.nou@stud.ubbcluj.ro", "Test Nou",
                "drept", "UBB Drept", "Drept", "Anul 2", "DR-2");
        StudentProfileResponse newProfile = communityService.getMyProfile(newUser);
        assertThat(newProfile.name()).isEqualTo("Test Nou");
        assertThat(newProfile.facultyId()).isEqualTo("drept");
    }

    @Test
    void registeredUsersDiscoverConnectAndMessageEachOther() {
        String email = "zzzzzz." + UUID.randomUUID() + "@stud.ubbcluj.ro";
        AuthResponse registered = authService.register(new RegisterRequest(
                "Zzzzzz",
                email,
                "student123",
                "fmi",
                "Informatica Romana",
                "Anul 3",
                "231"));
        AuthenticatedUser zzzUser = registered.user();

        try {
            communityService.updateMyProfile(zzzUser, new UpdateStudentProfileRequest(
                    "Zzzzzz",
                    "fmi",
                    "UBB FMI",
                    "Informatica Romana",
                    "Anul 3",
                    "231",
                    "Caut colegi de proiecte la FMI",
                    "Proiecte & Hackathon",
                    List.of("Coding", "Cafea", "Board games", "Drumetii")));

            List<StudentPeerResponse> alexPeers = communityService.discoverPeers(DEMO_USER, "fmi", "all");
            StudentPeerResponse zzzForAlex = alexPeers.stream()
                    .filter(p -> p.id().equals(zzzUser.userId()))
                    .findFirst()
                    .orElseThrow();
            assertThat(zzzForAlex.name()).isEqualTo("Zzzzzz");
            assertThat(zzzForAlex.commonInterests())
                    .containsExactlyInAnyOrder("Coding", "Cafea", "Board games", "Drumetii");
            assertThat(zzzForAlex.matchScore()).isEqualTo(14);
            assertThat(zzzForAlex.status()).isEqualTo("none");

            List<StudentPeerResponse> zzzPeers = communityService.discoverPeers(zzzUser, "all", "all");
            assertThat(zzzPeers).noneMatch(p -> p.id().equals(zzzUser.userId()));
            assertThat(zzzPeers).anyMatch(p -> p.id().equals(DEMO_USER.userId()));

            // Alex sends request -> pending for Alex, incoming for Zzzzzz
            StudentPeerResponse pending = communityService.sendConnectionRequest(DEMO_USER, zzzUser.userId());
            assertThat(pending.status()).isEqualTo("pending");
            assertThat(communityService.getConnections(zzzUser).incoming())
                    .extracting(StudentPeerResponse::id)
                    .contains(DEMO_USER.userId());

            // Zzzzzz accepts -> connected for both
            StudentPeerResponse connected = communityService.acceptIncomingRequest(zzzUser, DEMO_USER.userId());
            assertThat(connected.status()).isEqualTo("connected");
            assertThat(communityService.getConnections(DEMO_USER).connected())
                    .extracting(StudentPeerResponse::id)
                    .contains(zzzUser.userId());

            // Bidirectional chat
            DirectMessageResponse fromAlex = communityService.sendMessage(
                    DEMO_USER, zzzUser.userId(), new SendMessageRequest("Salut Zzzzzz!"));
            assertThat(fromAlex.sender()).isEqualTo("me");

            DirectMessageResponse fromZzz = communityService.sendMessage(
                    zzzUser, DEMO_USER.userId(), new SendMessageRequest("Salut Alex!"));
            assertThat(fromZzz.sender()).isEqualTo("me");

            List<DirectMessageResponse> alexThread = communityService.getMessages(DEMO_USER, zzzUser.userId());
            assertThat(alexThread).extracting(DirectMessageResponse::sender).containsExactly("me", "peer");

            List<DirectMessageResponse> zzzThread = communityService.getMessages(zzzUser, DEMO_USER.userId());
            assertThat(zzzThread).extracting(DirectMessageResponse::sender).containsExactly("peer", "me");
        } finally {
            String pairKey = StudentConnection.buildPairKey(DEMO_USER.userId(), zzzUser.userId());
            connectionRepository.deleteById(pairKey);
            profileRepository.deleteById(zzzUser.userId());
        }
    }
}
