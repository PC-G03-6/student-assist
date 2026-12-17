package ro.studentassist.schedule.dto;

/**
 * DTO care descrie o suprapunere între două activități de orar.
 */
public record ScheduleConflictDto(
        String firstEventId,
        String firstSubjectName,
        String firstType,
        String secondEventId,
        String secondSubjectName,
        String secondType,
        String day,
        String firstTimeRange,
        String secondTimeRange,
        String message
) {
}
