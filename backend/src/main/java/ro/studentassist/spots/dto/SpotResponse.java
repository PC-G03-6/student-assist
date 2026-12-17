package ro.studentassist.spots.dto;

import java.util.List;

import ro.studentassist.spots.model.Spot;
import ro.studentassist.spots.model.SpotComment;

public record SpotResponse(
        String id,
        String name,
        String category,
        String categoryLabel,
        String neighborhood,
        String address,
        double latitude,
        double longitude,
        String priceLevel,
        String description,
        String studentTip,
        List<String> tags,
        String recommendedBy,
        String recommendedFaculty,
        String createdAt,
        int upvotes,
        boolean upvotedByMe,
        boolean saved,
        List<SpotCommentResponse> comments) {

    /** Converts a Spot entity and its comments into its API representation. */
    public static SpotResponse from(Spot spot, List<SpotComment> comments) {
        List<SpotCommentResponse> commentResponses = comments == null
                ? List.of()
                : comments.stream().map(SpotCommentResponse::from).toList();
        return new SpotResponse(
                spot.getId(),
                spot.getName(),
                spot.getCategory(),
                spot.getCategoryLabel(),
                spot.getNeighborhood(),
                spot.getAddress(),
                spot.getLatitude(),
                spot.getLongitude(),
                spot.getPriceLevel(),
                spot.getDescription(),
                spot.getStudentTip(),
                spot.getTags(),
                spot.getRecommendedBy(),
                spot.getRecommendedFaculty(),
                spot.getCreatedAt(),
                spot.getUpvotes(),
                spot.isUpvotedByMe(),
                spot.isSaved(),
                commentResponses);
    }
}
