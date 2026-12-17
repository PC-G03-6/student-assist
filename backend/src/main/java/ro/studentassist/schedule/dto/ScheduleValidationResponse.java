package ro.studentassist.schedule.dto;

import java.util.List;

/**
 * Răspunsul validării selecției de ore, incluzând eventualele suprapuneri detectate.
 */
public record ScheduleValidationResponse(
        boolean valid,
        int totalSelected,
        List<ScheduleConflictDto> conflicts
) {
}
