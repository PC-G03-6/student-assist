package ro.studentassist.schedule.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Slot custom introdus de student în browser, trimis pentru verificarea suprapunerilor.
 */
public record CustomEventSlotRequest(
        String id,
        @NotBlank String subjectName,
        String type,
        @NotBlank String day,
        @NotBlank String startTime,
        @NotBlank String endTime,
        String frequency
) {
}
