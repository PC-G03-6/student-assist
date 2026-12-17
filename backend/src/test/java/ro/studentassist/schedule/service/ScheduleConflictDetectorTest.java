package ro.studentassist.schedule.service;

import org.junit.jupiter.api.Test;
import ro.studentassist.schedule.dto.CustomEventSlotRequest;
import ro.studentassist.schedule.dto.ScheduleConflictDto;
import ro.studentassist.schedule.exception.InvalidScheduleQueryException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScheduleConflictDetectorTest {

    private final ScheduleConflictDetector detector = new ScheduleConflictDetector();

    @Test
    void findConflicts_detectsExactAndPartialOverlaps() {
        ScheduleConflictDetector.EventSlot a = slot("e1", "LFTC", "Curs", "Luni", 1, 480, 600, "all");
        ScheduleConflictDetector.EventSlot b = slot("e2", "IAC", "Curs", "Luni", 1, 510, 630, "all");

        List<ScheduleConflictDto> conflicts = detector.findConflicts(List.of(a, b));
        assertThat(conflicts).hasSize(1);
        assertThat(conflicts.get(0).firstEventId()).isEqualTo("e1");
        assertThat(conflicts.get(0).secondEventId()).isEqualTo("e2");
        assertThat(conflicts.get(0).message()).contains("Suprapunere Luni");
    }

    @Test
    void findConflicts_allowsBackToBackClassesWithoutOverlap() {
        ScheduleConflictDetector.EventSlot morning = slot("e1", "LFTC", "Seminar", "Luni", 1, 480, 600, "all");
        ScheduleConflictDetector.EventSlot next = slot("e2", "PPD", "Curs", "Luni", 1, 600, 720, "all");

        assertThat(detector.findConflicts(List.of(morning, next))).isEmpty();
    }

    @Test
    void findConflicts_handlesAlternatingWeeksProperly() {
        ScheduleConflictDetector.EventSlot w1 = slot("e1", "Cloud", "Laborator", "Marti", 2, 480, 600, "week1");
        ScheduleConflictDetector.EventSlot w2 = slot("e2", "Mobile", "Laborator", "Marti", 2, 480, 600, "week2");
        ScheduleConflictDetector.EventSlot weekly = slot("e3", "LFTC", "Curs", "Marti", 2, 480, 600, "all");

        // week1 and week2 at same time do NOT overlap
        assertThat(detector.findConflicts(List.of(w1, w2))).isEmpty();

        // weekly ("all") overlaps with both week1 and week2
        assertThat(detector.findConflicts(List.of(w1, weekly))).hasSize(1);
        assertThat(detector.findConflicts(List.of(w2, weekly))).hasSize(1);
    }

    @Test
    void findConflicts_allowsSameTimeOnDifferentDays() {
        ScheduleConflictDetector.EventSlot mon = slot("e1", "LFTC", "Curs", "Luni", 1, 600, 720, "all");
        ScheduleConflictDetector.EventSlot tue = slot("e2", "PPD", "Curs", "Marti", 2, 600, 720, "all");

        assertThat(detector.findConflicts(List.of(mon, tue))).isEmpty();
    }

    @Test
    void fromCustomSlot_parsesValidSlotAndRejectsInvalidTimeRange() {
        ScheduleConflictDetector.EventSlot valid = detector.fromCustomSlot(
                new CustomEventSlotRequest("c1", "Hackathon", "Laborator", "Marți", "10:00", "12:00", "week1")
        );
        assertThat(valid.dayIndex()).isEqualTo(2);
        assertThat(valid.startMinutes()).isEqualTo(600);
        assertThat(valid.endMinutes()).isEqualTo(720);
        assertThat(valid.frequency()).isEqualTo("week1");

        assertThatThrownBy(() -> detector.fromCustomSlot(
                new CustomEventSlotRequest("c2", "Invalid", "Curs", "Luni", "12:00", "10:00", "all")
        )).isInstanceOf(InvalidScheduleQueryException.class);
    }

    private ScheduleConflictDetector.EventSlot slot(
            String id,
            String subject,
            String type,
            String day,
            int dayIndex,
            int startMinutes,
            int endMinutes,
            String frequency
    ) {
        return new ScheduleConflictDetector.EventSlot(
                id,
                subject,
                type,
                day,
                dayIndex,
                startMinutes,
                endMinutes,
                String.format("%02d:%02d", startMinutes / 60, startMinutes % 60),
                String.format("%02d:%02d", endMinutes / 60, endMinutes % 60),
                frequency
        );
    }
}
