package ro.studentassist.spots.dto;

import ro.studentassist.spots.model.SpotComment;

public record SpotCommentResponse(
        String id,
        String author,
        String faculty,
        String text,
        String createdAt) {

    /** Converts a SpotComment entity into its API representation. */
    public static SpotCommentResponse from(SpotComment comment) {
        return new SpotCommentResponse(
                comment.getId(),
                comment.getAuthor(),
                comment.getFaculty(),
                comment.getText(),
                comment.getCreatedAt());
    }
}
