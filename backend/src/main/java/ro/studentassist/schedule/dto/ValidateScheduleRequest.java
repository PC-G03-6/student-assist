package ro.studentassist.schedule.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import java.util.List;

/**
 * Cerere de validare a selecției de ore (oficiale + custom) pentru detectarea suprapunerilor.
 */
public record ValidateScheduleRequest(
        @NotBlank String groupId,
        String subgroup,
        List<String> selectedEventIds,
        List<@Valid CustomEventSlotRequest> customEvents
) {
}
