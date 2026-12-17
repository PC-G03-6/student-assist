package ro.studentassist.spots.dto;

import java.util.List;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;

public record CreateSpotRequest(
        @NotBlank String name,
        @NotBlank String category,
        @NotBlank String neighborhood,
        @NotBlank String address,
        @DecimalMin("-90.0") @DecimalMax("90.0") double latitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") double longitude,
        @NotBlank String priceLevel,
        @NotBlank String description,
        String studentTip,
        List<String> tags,
        String recommendedBy,
        String recommendedFaculty) {
}
