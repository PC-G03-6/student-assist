package ro.studentassist.community.service;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ro.studentassist.auth.AuthContext;
import ro.studentassist.auth.AuthenticatedUser;
import ro.studentassist.community.dto.ConnectionsSummaryResponse;
import ro.studentassist.community.dto.DirectMessageResponse;
import ro.studentassist.community.dto.SendMessageRequest;
import ro.studentassist.community.dto.StudentPeerResponse;
import ro.studentassist.community.dto.StudentProfileResponse;
import ro.studentassist.community.dto.UpdateStudentProfileRequest;
import ro.studentassist.community.exception.InvalidConnectionStateException;
import ro.studentassist.community.exception.PeerNotFoundException;
import ro.studentassist.community.model.ConnectionStatus;
import ro.studentassist.community.model.DirectMessage;
import ro.studentassist.community.model.StudentConnection;
import ro.studentassist.community.model.StudentPeer;
import ro.studentassist.community.model.StudentProfile;
import ro.studentassist.community.repository.DirectMessageRepository;
import ro.studentassist.community.repository.StudentConnectionRepository;
import ro.studentassist.community.repository.StudentPeerRepository;
import ro.studentassist.community.repository.StudentProfileRepository;

@Service
@RequiredArgsConstructor
public class CommunityService {

    public static final String DEFAULT_PROFILE_ID = "me";

    private static final DateTimeFormatter CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private static final Map<String, String> FACULTY_LABELS = Map.of(
            "fmi", "UBB FMI",
            "fsega", "UBB FSEGA",
            "drept", "UBB Drept");

    private static final List<String[]> AVATAR_PALETTE = List.of(
            new String[] { "#eff6ff", "#1d4ed8" },
            new String[] { "#fff7ed", "#c2410c" },
            new String[] { "#ecfdf5", "#047857" },
            new String[] { "#f5f3ff", "#6d28d9" },
            new String[] { "#fff1f2", "#be123c" },
            new String[] { "#fffbeb", "#b45309" });

    private final StudentProfileRepository profileRepository;
    private final StudentPeerRepository peerRepository;
    private final StudentConnectionRepository connectionRepository;
    private final DirectMessageRepository messageRepository;
    private final AuthContext authContext;

    /** Returns the current student's profile along with the count of compatible peers. */
    public StudentProfileResponse getMyProfile(AuthenticatedUser user) {
        StudentProfile profile = getOrCreateProfileForUser(user);
        long compatible = countCompatiblePeers(profile);
        return StudentProfileResponse.from(profile, compatible);
    }

    /** Updates the current student's profile and recalculates compatible peer count. */
    public StudentProfileResponse updateMyProfile(
            AuthenticatedUser user,
            UpdateStudentProfileRequest request) {
        StudentProfile profile = getOrCreateProfileForUser(user);
        String facultyId = request.facultyId().trim().toLowerCase(Locale.ROOT);
        String facultyLabel = (request.facultyLabel() == null || request.facultyLabel().isBlank())
                ? FACULTY_LABELS.getOrDefault(facultyId, "UBB")
                : request.facultyLabel().trim();

        profile.setName(request.name().trim());
        profile.setFacultyId(facultyId);
        profile.setFacultyLabel(facultyLabel);
        profile.setSpecialization(request.specialization().trim());
        profile.setYear(request.year().trim());
        profile.setGroupCode(request.group() == null || request.group().isBlank()
                ? profile.getGroupCode()
                : request.group().trim());
        profile.setBio(request.bio() == null ? "" : request.bio().trim());
        profile.setLookingFor(request.lookingFor().trim());
        profile.setInterests(request.interests());

        StudentProfile saved = profileRepository.save(profile);
        authContext.syncUserIdentity(
                saved.getId(),
                saved.getName(),
                saved.getFacultyId(),
                saved.getFacultyLabel(),
                saved.getSpecialization(),
                saved.getYear(),
                saved.getGroupCode());
        return StudentProfileResponse.from(saved, countCompatiblePeers(saved));
    }

    /**
     * Discovers student peers filtered by faculty and interest, ranked by same-faculty priority
     * and common interests count. Includes both real registered students and seeded demo peers.
     */
    public List<StudentPeerResponse> discoverPeers(
            AuthenticatedUser user,
            String facultyFilter,
            String interestFilter) {
        StudentProfile me = getOrCreateProfileForUser(user);
        String normalizedFaculty = facultyFilter == null ? "" : facultyFilter.trim().toLowerCase(Locale.ROOT);
        String normalizedInterest = interestFilter == null ? "" : interestFilter.trim().toLowerCase(Locale.ROOT);
        Map<String, ConnectionStatus> connectionMap = loadConnectionMap(me.getId());

        return loadCandidatesExcluding(me.getId()).stream()
                .filter(candidate -> matchesFacultyFilter(candidate, normalizedFaculty, me.getFacultyId()))
                .filter(candidate -> matchesInterestFilter(candidate, normalizedInterest))
                .map(candidate -> toPeerResponse(
                        candidate,
                        me,
                        connectionMap.getOrDefault(candidate.id(), ConnectionStatus.NONE)))
                .sorted(Comparator.comparingInt(StudentPeerResponse::matchScore).reversed()
                        .thenComparing(StudentPeerResponse::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** Returns grouped connection lists (incoming requests, connected peers, pending requests). */
    public ConnectionsSummaryResponse getConnections(AuthenticatedUser user) {
        StudentProfile me = getOrCreateProfileForUser(user);
        List<PeerCandidate> all = loadCandidatesExcluding(me.getId());
        Map<String, ConnectionStatus> connectionMap = loadConnectionMap(me.getId());

        List<StudentPeerResponse> incoming = filterByStatus(all, connectionMap, ConnectionStatus.INCOMING, me);
        List<StudentPeerResponse> connected = filterByStatus(all, connectionMap, ConnectionStatus.CONNECTED, me);
        List<StudentPeerResponse> pending = filterByStatus(all, connectionMap, ConnectionStatus.PENDING, me);

        return new ConnectionsSummaryResponse(incoming, connected, pending);
    }

    /** Sends a connection request to a peer or registered student whose status is NONE. */
    @Transactional
    public StudentPeerResponse sendConnectionRequest(AuthenticatedUser user, String peerId) {
        StudentProfile me = getOrCreateProfileForUser(user);
        if (me.getId().equals(peerId)) {
            throw new InvalidConnectionStateException("Cannot send a connection request to yourself.");
        }
        PeerCandidate target = findCandidateOrThrow(me.getId(), peerId);
        String pairKey = StudentConnection.buildPairKey(me.getId(), peerId);
        connectionRepository.findById(pairKey).ifPresent(existing -> {
            throw new InvalidConnectionStateException(
                    "Cannot send request when connection status is "
                            + existing.statusFor(me.getId()).toApiValue());
        });

        StudentConnection created = StudentConnection.builder()
                .pairKey(pairKey)
                .requesterId(me.getId())
                .addresseeId(peerId)
                .accepted(false)
                .updatedEpochMs(System.currentTimeMillis())
                .build();
        connectionRepository.save(created);
        return toPeerResponse(target, me, ConnectionStatus.PENDING);
    }

    /** Accepts an incoming connection request and initializes a welcome message for demo peers. */
    @Transactional
    public StudentPeerResponse acceptIncomingRequest(AuthenticatedUser user, String peerId) {
        StudentProfile me = getOrCreateProfileForUser(user);
        PeerCandidate target = findCandidateOrThrow(me.getId(), peerId);
        String pairKey = StudentConnection.buildPairKey(me.getId(), peerId);
        StudentConnection conn = connectionRepository.findById(pairKey)
                .orElseThrow(() -> new InvalidConnectionStateException(
                        "Cannot accept request when connection status is none"));

        if (conn.isAccepted() || !me.getId().equals(conn.getAddresseeId())) {
            throw new InvalidConnectionStateException(
                    "Cannot accept request when connection status is "
                            + conn.statusFor(me.getId()).toApiValue());
        }

        conn.setAccepted(true);
        conn.setUpdatedEpochMs(System.currentTimeMillis());
        connectionRepository.save(conn);

        if (target.demoPeer() && !messageRepository.existsByConversationKey(pairKey)) {
            String spot = (target.favoriteSpot() == null || target.favoriteSpot().isBlank())
                    ? "campus"
                    : target.favoriteSpot();
            DirectMessage welcome = DirectMessage.builder()
                    .id("m-" + UUID.randomUUID())
                    .peerId(peerId)
                    .conversationKey(pairKey)
                    .senderId(peerId)
                    .sender("peer")
                    .text("Salut! Ma bucur ca ne-am conectat. Ne vedem pe la " + spot + " sau la facultate!")
                    .timestamp(LocalTime.now().format(CLOCK_FORMAT))
                    .createdEpochMs(System.currentTimeMillis())
                    .build();
            messageRepository.save(welcome);
        }

        return toPeerResponse(target, me, ConnectionStatus.CONNECTED);
    }

    /** Declines an incoming request, cancels a pending request, or removes an existing connection. */
    @Transactional
    public StudentPeerResponse removeOrDeclineConnection(AuthenticatedUser user, String peerId) {
        StudentProfile me = getOrCreateProfileForUser(user);
        PeerCandidate target = findCandidateOrThrow(me.getId(), peerId);
        String pairKey = StudentConnection.buildPairKey(me.getId(), peerId);
        if (connectionRepository.existsById(pairKey)) {
            connectionRepository.deleteById(pairKey);
        }
        return toPeerResponse(target, me, ConnectionStatus.NONE);
    }

    /** Lists chronological messages exchanged between the authenticated student and the target peer. */
    public List<DirectMessageResponse> getMessages(AuthenticatedUser user, String peerId) {
        String myId = getOrCreateProfileForUser(user).getId();
        findCandidateOrThrow(myId, peerId);
        String pairKey = StudentConnection.buildPairKey(myId, peerId);
        return messageRepository.findByConversationKeyOrderByCreatedEpochMsAsc(pairKey).stream()
                .map(msg -> DirectMessageResponse.from(msg, myId))
                .toList();
    }

    /** Sends a direct message from the authenticated student to a connected peer or student. */
    @Transactional
    public DirectMessageResponse sendMessage(
            AuthenticatedUser user,
            String peerId,
            SendMessageRequest request) {
        String myId = getOrCreateProfileForUser(user).getId();
        findCandidateOrThrow(myId, peerId);
        String pairKey = StudentConnection.buildPairKey(myId, peerId);
        StudentConnection conn = connectionRepository.findById(pairKey)
                .filter(StudentConnection::isAccepted)
                .orElseThrow(() -> new InvalidConnectionStateException(
                        "Cannot send messages unless connected with peer " + peerId));

        conn.setUpdatedEpochMs(System.currentTimeMillis());
        connectionRepository.save(conn);

        DirectMessage msg = DirectMessage.builder()
                .id("m-" + UUID.randomUUID())
                .peerId(peerId)
                .conversationKey(pairKey)
                .senderId(myId)
                .sender("me")
                .text(request.text().trim())
                .timestamp(LocalTime.now().format(CLOCK_FORMAT))
                .createdEpochMs(System.currentTimeMillis())
                .build();

        return DirectMessageResponse.from(messageRepository.save(msg), myId);
    }

    private StudentProfile getOrCreateProfileForUser(AuthenticatedUser user) {
        String profileId = (user != null && user.userId() != null && !user.userId().isBlank())
                ? user.userId()
                : DEFAULT_PROFILE_ID;
        return profileRepository.findById(profileId).orElseGet(() -> {
            StudentProfile created = buildDefaultProfile(profileId, user);
            try {
                return profileRepository.save(created);
            } catch (DataIntegrityViolationException ex) {
                return profileRepository.findById(profileId).orElseThrow(() -> ex);
            }
        });
    }

    private StudentProfile buildDefaultProfile(String profileId, AuthenticatedUser user) {
        String facultyId = (user != null && user.facultyId() != null && !user.facultyId().isBlank())
                ? user.facultyId()
                : "fmi";
        String facultyLabel = (user != null && user.facultyLabel() != null && !user.facultyLabel().isBlank())
                ? user.facultyLabel()
                : FACULTY_LABELS.getOrDefault(facultyId, "UBB FMI");
        StudentProfile created = StudentProfile.builder()
                .id(profileId)
                .name(user != null && user.name() != null && !user.name().isBlank() ? user.name() : "Alex Popescu")
                .facultyId(facultyId)
                .facultyLabel(facultyLabel)
                .specialization(user != null && user.specialization() != null && !user.specialization().isBlank()
                        ? user.specialization()
                        : "Informatica Romana")
                .year(user != null && user.year() != null && !user.year().isBlank() ? user.year() : "Anul 1")
                .groupCode(user != null && user.group() != null && !user.group().isBlank() ? user.group() : "211")
                .bio("")
                .lookingFor("Coleg de studiu")
                .build();
        created.setInterests(List.of("Coding", "Cafea"));
        return created;
    }

    private PeerCandidate findCandidateOrThrow(String myId, String peerId) {
        return loadCandidatesExcluding(myId).stream()
                .filter(c -> c.id().equals(peerId))
                .findFirst()
                .orElseThrow(() -> new PeerNotFoundException(peerId));
    }

    private List<PeerCandidate> loadCandidatesExcluding(String myId) {
        List<StudentProfile> allProfiles = profileRepository.findAll();
        Map<String, StudentProfile> profilesById = new HashMap<>();
        for (StudentProfile p : allProfiles) {
            profilesById.put(p.getId(), p);
        }

        Map<String, PeerCandidate> candidates = new LinkedHashMap<>();

        for (AuthenticatedUser account : authContext.listAllUsers()) {
            String userId = account.userId();
            if (myId.equals(userId)) {
                continue;
            }
            StudentProfile profile = profilesById.get(userId);
            if (profile == null) {
                profile = buildDefaultProfile(userId, account);
            }
            candidates.put(userId, fromProfile(profile));
        }

        for (StudentProfile profile : allProfiles) {
            if (!myId.equals(profile.getId())) {
                candidates.putIfAbsent(profile.getId(), fromProfile(profile));
            }
        }

        for (StudentPeer demoPeer : peerRepository.findAll()) {
            if (!myId.equals(demoPeer.getId())) {
                candidates.putIfAbsent(demoPeer.getId(), fromDemoPeer(demoPeer));
            }
        }

        return List.copyOf(candidates.values());
    }

    private Map<String, ConnectionStatus> loadConnectionMap(String myId) {
        Map<String, ConnectionStatus> map = new HashMap<>();
        for (StudentConnection conn : connectionRepository.findByRequesterIdOrAddresseeId(myId, myId)) {
            String otherId = myId.equals(conn.getRequesterId())
                    ? conn.getAddresseeId()
                    : conn.getRequesterId();
            map.put(otherId, conn.statusFor(myId));
        }
        return map;
    }

    private long countCompatiblePeers(StudentProfile profile) {
        return loadCandidatesExcluding(profile.getId()).stream()
                .filter(candidate -> !computeCommonInterests(candidate, profile).isEmpty())
                .count();
    }

    private List<StudentPeerResponse> filterByStatus(
            List<PeerCandidate> all,
            Map<String, ConnectionStatus> connectionMap,
            ConnectionStatus targetStatus,
            StudentProfile me) {
        return all.stream()
                .filter(c -> connectionMap.getOrDefault(c.id(), ConnectionStatus.NONE) == targetStatus)
                .map(c -> toPeerResponse(c, me, targetStatus))
                .sorted(Comparator.comparing(StudentPeerResponse::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private StudentPeerResponse toPeerResponse(
            PeerCandidate candidate,
            StudentProfile me,
            ConnectionStatus status) {
        List<String> common = computeCommonInterests(candidate, me);
        int sameFacultyBonus = candidate.facultyId().equalsIgnoreCase(me.getFacultyId()) ? 10 : 0;
        int matchScore = sameFacultyBonus + common.size();
        return new StudentPeerResponse(
                candidate.id(),
                candidate.name(),
                candidate.initials(),
                candidate.avatarBg(),
                candidate.avatarColor(),
                candidate.facultyId(),
                candidate.facultyLabel(),
                candidate.specialization(),
                candidate.year(),
                candidate.bio(),
                candidate.lookingFor(),
                candidate.interests(),
                common,
                matchScore,
                candidate.favoriteSpot(),
                status.toApiValue());
    }

    private List<String> computeCommonInterests(PeerCandidate candidate, StudentProfile me) {
        Set<String> myInterestsLower = me.getInterests().stream()
                .map(i -> i.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        return candidate.interests().stream()
                .filter(i -> myInterestsLower.contains(i.toLowerCase(Locale.ROOT)))
                .toList();
    }

    private static PeerCandidate fromProfile(StudentProfile profile) {
        String[] colors = AVATAR_PALETTE.get(
                Math.floorMod(profile.getId().hashCode(), AVATAR_PALETTE.size()));
        String bio = profile.getBio() == null ? "" : profile.getBio();
        return new PeerCandidate(
                profile.getId(),
                profile.getName(),
                computeInitials(profile.getName()),
                colors[0],
                colors[1],
                profile.getFacultyId(),
                profile.getFacultyLabel(),
                profile.getSpecialization(),
                profile.getYear(),
                bio,
                profile.getLookingFor(),
                profile.getInterests(),
                "",
                false);
    }

    private static PeerCandidate fromDemoPeer(StudentPeer peer) {
        return new PeerCandidate(
                peer.getId(),
                peer.getName(),
                peer.getInitials(),
                peer.getAvatarBg(),
                peer.getAvatarColor(),
                peer.getFacultyId(),
                peer.getFacultyLabel(),
                peer.getSpecialization(),
                peer.getYear(),
                peer.getBio() == null ? "" : peer.getBio(),
                peer.getLookingFor(),
                peer.getInterests(),
                peer.getFavoriteSpot() == null ? "" : peer.getFavoriteSpot(),
                true);
    }

    private static String computeInitials(String name) {
        if (name == null || name.isBlank()) {
            return "ST";
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            String single = parts[0].toUpperCase(Locale.ROOT);
            return single.length() >= 2 ? single.substring(0, 2) : single;
        }
        String first = parts[0].substring(0, 1).toUpperCase(Locale.ROOT);
        String last = parts[parts.length - 1].substring(0, 1).toUpperCase(Locale.ROOT);
        return first + last;
    }

    private static boolean matchesFacultyFilter(
            PeerCandidate candidate,
            String normalizedFaculty,
            String myFacultyId) {
        if (normalizedFaculty.isEmpty() || "all".equals(normalizedFaculty)) {
            return true;
        }
        if ("mine".equals(normalizedFaculty)) {
            return candidate.facultyId().equalsIgnoreCase(myFacultyId);
        }
        return candidate.facultyId().equalsIgnoreCase(normalizedFaculty);
    }

    private static boolean matchesInterestFilter(PeerCandidate candidate, String normalizedInterest) {
        if (normalizedInterest.isEmpty() || "all".equals(normalizedInterest)) {
            return true;
        }
        return candidate.interests().stream()
                .anyMatch(i -> i.toLowerCase(Locale.ROOT).equals(normalizedInterest));
    }

    private record PeerCandidate(
            String id,
            String name,
            String initials,
            String avatarBg,
            String avatarColor,
            String facultyId,
            String facultyLabel,
            String specialization,
            String year,
            String bio,
            String lookingFor,
            List<String> interests,
            String favoriteSpot,
            boolean demoPeer) {
    }
}
