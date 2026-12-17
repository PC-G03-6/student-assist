package ro.studentassist.schedule.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * Cerere de salvare a orarului personalizat al studentului autentificat.
 */
public record SavePersonalScheduleRequest(
        @NotBlank String groupId,
        String subgroup,
        @NotEmpty List<String> selectedEventIds
) {
}
