package ro.studentassist.schedule.dto;

import java.util.List;

/**
 * DTO de răspuns pentru endpoint-ul {@code GET /api/schedule?group={id}}.
 */
public record ScheduleResponseDto(
        GroupDto group,
        SpecializationDto specialization,
        int totalEvents,
        List<ScheduleEventDto> events,
        List<ScheduleSubjectDto> subjects
) {
    public ScheduleResponseDto(
            GroupDto group,
            SpecializationDto specialization,
            int totalEvents,
            List<ScheduleEventDto> events
    ) {
        this(group, specialization, totalEvents, events, List.of());
    }
}
