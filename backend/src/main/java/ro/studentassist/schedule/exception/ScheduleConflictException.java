package ro.studentassist.schedule.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import ro.studentassist.schedule.dto.ScheduleConflictDto;

import java.util.List;

/**
 * Excepție aruncată când selecția de activități de orar conține suprapuneri de timp.
 */
@Getter
@ResponseStatus(HttpStatus.CONFLICT)
public class ScheduleConflictException extends RuntimeException {

    private final List<ScheduleConflictDto> conflicts;

    public ScheduleConflictException(List<ScheduleConflictDto> conflicts) {
        super(buildMessage(conflicts));
        this.conflicts = conflicts == null ? List.of() : List.copyOf(conflicts);
    }

    private static String buildMessage(List<ScheduleConflictDto> conflicts) {
        if (conflicts == null || conflicts.isEmpty()) {
            return "Schedule contains overlapping classes";
        }
        String first = conflicts.get(0).message();
        if (conflicts.size() == 1) {
            return first;
        }
        return first + " (+" + (conflicts.size() - 1) + " alte suprapuneri)";
    }
}
