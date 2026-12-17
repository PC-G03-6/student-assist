package ro.studentassist.schedule.dto;

import java.util.List;

/**
 * Răspunsul pentru orarul personalizat al studentului autentificat.
 */
public record PersonalScheduleResponseDto(
        boolean configured,
        GroupDto group,
        SpecializationDto specialization,
        String subgroup,
        List<String> selectedEventIds,
        int totalEvents,
        List<ScheduleEventDto> events
) {
}
