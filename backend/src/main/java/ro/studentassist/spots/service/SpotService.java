package ro.studentassist.spots.service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ro.studentassist.spots.dto.CreateSpotCommentRequest;
import ro.studentassist.spots.dto.CreateSpotRequest;
import ro.studentassist.spots.dto.SpotCommentResponse;
import ro.studentassist.spots.dto.SpotResponse;
import ro.studentassist.spots.exception.InvalidSpotDataException;
import ro.studentassist.spots.exception.SpotNotFoundException;
import ro.studentassist.spots.model.Spot;
import ro.studentassist.spots.model.SpotComment;
import ro.studentassist.spots.repository.SpotCommentRepository;
import ro.studentassist.spots.repository.SpotRepository;

@Service
@RequiredArgsConstructor
public class SpotService {

    private static final Map<String, String> CATEGORY_LABELS = Map.of(
            "cafe", "Cafenea",
            "pub", "Pub & Bar",
            "food", "Mancare",
            "study", "Studiu",
            "chill", "Relaxare");

    private static final Set<String> VALID_PRICE_LEVELS = Set.of("Gratis", "$", "$$", "$$$");

    private final SpotRepository spotRepository;
    private final SpotCommentRepository spotCommentRepository;

    /**
     * Lists student hangout spots filtered by category, search query, and saved flag,
     * sorted either by popularity (default) or newest first.
     */
    public List<SpotResponse> findAll(String category, String query, String sort, Boolean savedOnly) {
        List<Spot> allSpots = spotRepository.findAll();
        if (allSpots.isEmpty()) {
            return List.of();
        }

        String normalizedCategory = category == null ? "" : category.trim().toLowerCase(Locale.ROOT);
        String normalizedQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String normalizedSort = sort == null ? "popular" : sort.trim().toLowerCase(Locale.ROOT);

        List<Spot> filtered = allSpots.stream()
                .filter(spot -> normalizedCategory.isEmpty()
                        || "all".equals(normalizedCategory)
                        || spot.getCategory().equalsIgnoreCase(normalizedCategory))
                .filter(spot -> !Boolean.TRUE.equals(savedOnly) || spot.isSaved())
                .filter(spot -> normalizedQuery.isEmpty() || matchesQuery(spot, normalizedQuery))
                .sorted(buildComparator(normalizedSort))
                .toList();

        if (filtered.isEmpty()) {
            return List.of();
        }

        List<String> spotIds = filtered.stream().map(Spot::getId).toList();
        Map<String, List<SpotComment>> commentsBySpot = spotCommentRepository
                .findBySpotIdInOrderByCreatedEpochMsAsc(spotIds)
                .stream()
                .collect(Collectors.groupingBy(SpotComment::getSpotId));

        return filtered.stream()
                .map(spot -> SpotResponse.from(spot, commentsBySpot.getOrDefault(spot.getId(), List.of())))
                .toList();
    }

    /** Returns a single spot along with its comments, or throws SpotNotFoundException. */
    public SpotResponse getById(String id) {
        Spot spot = getEntityOrThrow(id);
        List<SpotComment> comments = spotCommentRepository.findBySpotIdOrderByCreatedEpochMsAsc(id);
        return SpotResponse.from(spot, comments);
    }

    /** Creates and persists a new student hangout spot recommendation. */
    public SpotResponse create(CreateSpotRequest request) {
        String category = request.category().trim().toLowerCase(Locale.ROOT);
        String categoryLabel = CATEGORY_LABELS.get(category);
        if (categoryLabel == null) {
            throw new InvalidSpotDataException("Invalid spot category: " + request.category());
        }

        String priceLevel = request.priceLevel().trim();
        if (!VALID_PRICE_LEVELS.contains(priceLevel)) {
            throw new InvalidSpotDataException("Invalid priceLevel: " + request.priceLevel());
        }

        String studentTip = isBlank(request.studentTip())
                ? "Recomandat de colegii din comunitatea UBB."
                : request.studentTip().trim();
        String recommendedBy = isBlank(request.recommendedBy())
                ? "Student UBB"
                : request.recommendedBy().trim();
        String recommendedFaculty = isBlank(request.recommendedFaculty())
                ? "UBB"
                : request.recommendedFaculty().trim();

        Spot spot = Spot.builder()
                .id("spot-" + UUID.randomUUID())
                .name(request.name().trim())
                .category(category)
                .categoryLabel(categoryLabel)
                .neighborhood(request.neighborhood().trim())
                .address(request.address().trim())
                .latitude(request.latitude())
                .longitude(request.longitude())
                .priceLevel(priceLevel)
                .description(request.description().trim())
                .studentTip(studentTip)
                .recommendedBy(recommendedBy)
                .recommendedFaculty(recommendedFaculty)
                .createdAt(LocalDate.now().toString())
                .upvotes(1)
                .upvotedByMe(true)
                .saved(false)
                .build();
        spot.setTags(request.tags());

        Spot saved = spotRepository.save(spot);
        return SpotResponse.from(saved, List.of());
    }

    /** Toggles the current student's upvote on a spot. */
    public SpotResponse toggleUpvote(String id) {
        Spot spot = getEntityOrThrow(id);
        if (spot.isUpvotedByMe()) {
            spot.setUpvotedByMe(false);
            spot.setUpvotes(Math.max(0, spot.getUpvotes() - 1));
        } else {
            spot.setUpvotedByMe(true);
            spot.setUpvotes(spot.getUpvotes() + 1);
        }
        Spot saved = spotRepository.save(spot);
        List<SpotComment> comments = spotCommentRepository.findBySpotIdOrderByCreatedEpochMsAsc(id);
        return SpotResponse.from(saved, comments);
    }

    /** Toggles whether a spot is bookmarked/saved by the student. */
    public SpotResponse toggleSave(String id) {
        Spot spot = getEntityOrThrow(id);
        spot.setSaved(!spot.isSaved());
        Spot saved = spotRepository.save(spot);
        List<SpotComment> comments = spotCommentRepository.findBySpotIdOrderByCreatedEpochMsAsc(id);
        return SpotResponse.from(saved, comments);
    }

    /** Appends a new comment to an existing spot. */
    public SpotCommentResponse addComment(String spotId, CreateSpotCommentRequest request) {
        getEntityOrThrow(spotId);
        String author = isBlank(request.author()) ? "Student UBB" : request.author().trim();
        String faculty = isBlank(request.faculty()) ? "UBB" : request.faculty().trim();

        SpotComment comment = SpotComment.builder()
                .id("c-" + UUID.randomUUID())
                .spotId(spotId)
                .author(author)
                .faculty(faculty)
                .text(request.text().trim())
                .createdAt(LocalDate.now().toString())
                .createdEpochMs(System.currentTimeMillis())
                .build();

        return SpotCommentResponse.from(spotCommentRepository.save(comment));
    }

    /** Deletes a spot and all of its comments. */
    @Transactional
    public void delete(String id) {
        getEntityOrThrow(id);
        spotCommentRepository.deleteBySpotId(id);
        spotRepository.deleteById(id);
    }

    private Spot getEntityOrThrow(String id) {
        return spotRepository.findById(id).orElseThrow(() -> new SpotNotFoundException(id));
    }

    private static boolean matchesQuery(Spot spot, String q) {
        return containsIgnoreCase(spot.getName(), q)
                || containsIgnoreCase(spot.getNeighborhood(), q)
                || containsIgnoreCase(spot.getAddress(), q)
                || containsIgnoreCase(spot.getDescription(), q)
                || spot.getTags().stream().anyMatch(tag -> containsIgnoreCase(tag, q));
    }

    private static boolean containsIgnoreCase(String value, String queryLower) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(queryLower);
    }

    private static Comparator<Spot> buildComparator(String sort) {
        if ("new".equals(sort)) {
            return Comparator.comparing(Spot::getCreatedAt, Comparator.reverseOrder())
                    .thenComparing(Spot::getName, String.CASE_INSENSITIVE_ORDER);
        }
        return Comparator.comparingInt(Spot::getUpvotes).reversed()
                .thenComparing(Spot::getName, String.CASE_INSENSITIVE_ORDER);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
