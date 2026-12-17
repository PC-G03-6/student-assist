package ro.studentassist.spots.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateSpotCommentRequest(
        String author,
        String faculty,
        @NotBlank String text) {
}
