package ro.studentassist.schedule.dto;

import java.util.List;

/**
 * Rezumatul unei discipline din orarul unei grupe, incluzând clasificarea
 * obligatorie vs. opțională și ID-urile evenimentelor asociate.
 */
public record ScheduleSubjectDto(
        String id,
        String name,
        boolean mandatory,
        List<String> eventIds
) {
}
