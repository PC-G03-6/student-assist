package ro.studentassist.schedule.service;

import org.springframework.stereotype.Component;
import ro.studentassist.schedule.dto.CustomEventSlotRequest;
import ro.studentassist.schedule.dto.ScheduleConflictDto;
import ro.studentassist.schedule.entity.ScheduleEventEntity;
import ro.studentassist.schedule.exception.InvalidScheduleQueryException;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Detector de suprapuneri între activitățile din orar (intervale semi-deschise și periodicitate S1/S2).
 */
@Component
public class ScheduleConflictDetector {

    private static final Pattern CLOCK_PATTERN = Pattern.compile("^([01]?\\d|2[0-3]):([0-5]\\d)$");

    private static final Map<String, Integer> DAY_NAME_TO_INDEX = Map.of(
            "luni", 1,
            "marti", 2,
            "miercuri", 3,
            "joi", 4,
            "vineri", 5,
            "sambata", 6,
            "duminica", 7
    );

    private static final Map<Integer, String> INDEX_TO_DAY_NAME = Map.of(
            1, "Luni",
            2, "Marti",
            3, "Miercuri",
            4, "Joi",
            5, "Vineri",
            6, "Sambata",
            7, "Duminica"
    );

    public record EventSlot(
            String id,
            String subjectName,
            String type,
            String day,
            int dayIndex,
            int startMinutes,
            int endMinutes,
            String startTime,
            String endTime,
            String frequency
    ) {
    }

    public EventSlot fromEntity(ScheduleEventEntity entity) {
        int startMin = parseClockMinutesOrDefault(entity.getStartTime(), entity.getStartHour() * 60);
        int endMin = parseClockMinutesOrDefault(entity.getEndTime(), entity.getEndHour() * 60);
        String dayName = entity.getDayName() != null
                ? entity.getDayName()
                : INDEX_TO_DAY_NAME.getOrDefault(entity.getDayIndex(), "Luni");
        return new EventSlot(
                entity.getId(),
                entity.getSubjectName(),
                entity.getEventType(),
                dayName,
                entity.getDayIndex(),
                startMin,
                endMin,
                entity.getStartTime(),
                entity.getEndTime(),
                normalizeFrequency(entity.getFrequency())
        );
    }

    public EventSlot fromCustomSlot(CustomEventSlotRequest req) {
        int dayIndex = parseDayIndex(req.day());
        String canonicalDay = INDEX_TO_DAY_NAME.getOrDefault(dayIndex, req.day().trim());
        int startMin = parseClockMinutesStrict(req.startTime(), "startTime");
        int endMin = parseClockMinutesStrict(req.endTime(), "endTime");
        if (startMin >= endMin) {
            throw new InvalidScheduleQueryException(
                    "Invalid time interval '" + req.startTime() + " - " + req.endTime() + "': endTime must be after startTime");
        }

        String freq = normalizeFrequency(req.frequency());
        String type = (req.type() == null || req.type().isBlank()) ? "Custom" : req.type().trim();
        String id = (req.id() == null || req.id().isBlank())
                ? "custom-" + dayIndex + "-" + startMin + "-" + endMin
                : req.id().trim();

        return new EventSlot(
                id,
                req.subjectName().trim(),
                type,
                canonicalDay,
                dayIndex,
                startMin,
                endMin,
                formatMinutes(startMin),
                formatMinutes(endMin),
                freq
        );
    }

    public List<ScheduleConflictDto> findConflicts(List<EventSlot> slots) {
        if (slots == null || slots.size() < 2) {
            return List.of();
        }
        List<ScheduleConflictDto> conflicts = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            EventSlot a = slots.get(i);
            for (int j = i + 1; j < slots.size(); j++) {
                EventSlot b = slots.get(j);
                if (slotsConflict(a, b)) {
                    String firstRange = a.startTime() + " - " + a.endTime();
                    String secondRange = b.startTime() + " - " + b.endTime();
                    String message = String.format(
                            "Suprapunere %s (%s): %s (%s) cu %s (%s)",
                            a.day(),
                            firstRange.equals(secondRange) ? firstRange : firstRange + " / " + secondRange,
                            a.subjectName(),
                            a.type(),
                            b.subjectName(),
                            b.type()
                    );
                    conflicts.add(new ScheduleConflictDto(
                            a.id(),
                            a.subjectName(),
                            a.type(),
                            b.id(),
                            b.subjectName(),
                            b.type(),
                            a.day(),
                            firstRange,
                            secondRange,
                            message
                    ));
                }
            }
        }
        return conflicts;
    }

    public boolean slotsConflict(EventSlot a, EventSlot b) {
        if (a == null || b == null) {
            return false;
        }
        if (a.dayIndex() != b.dayIndex()) {
            return false;
        }
        if (!(a.startMinutes() < b.endMinutes() && b.startMinutes() < a.endMinutes())) {
            return false;
        }
        return frequenciesOverlap(a.frequency(), b.frequency());
    }

    private boolean frequenciesOverlap(String freqA, String freqB) {
        String normA = normalizeFrequency(freqA);
        String normB = normalizeFrequency(freqB);
        return "all".equals(normA) || "all".equals(normB) || normA.equals(normB);
    }

    private String normalizeFrequency(String raw) {
        if (raw == null || raw.isBlank()) {
            return "all";
        }
        String norm = normalizeAsciiLower(raw);
        if ("week1".equals(norm) || "s1".equals(norm)) {
            return "week1";
        }
        if ("week2".equals(norm) || "s2".equals(norm)) {
            return "week2";
        }
        return "all";
    }

    private int parseDayIndex(String day) {
        String norm = normalizeAsciiLower(day);
        if (norm.matches("[1-7]")) {
            return Integer.parseInt(norm);
        }
        Integer idx = DAY_NAME_TO_INDEX.get(norm);
        if (idx != null) {
            return idx;
        }
        throw new InvalidScheduleQueryException("Invalid weekday '" + day + "' in custom event");
    }

    private int parseClockMinutesStrict(String clock, String fieldName) {
        if (clock == null) {
            throw new InvalidScheduleQueryException("Missing '" + fieldName + "'");
        }
        Matcher matcher = CLOCK_PATTERN.matcher(clock.trim());
        if (!matcher.matches()) {
            throw new InvalidScheduleQueryException(
                    "Invalid " + fieldName + " '" + clock + "'. Expected HH:mm");
        }
        int hh = Integer.parseInt(matcher.group(1));
        int mm = Integer.parseInt(matcher.group(2));
        return hh * 60 + mm;
    }

    private int parseClockMinutesOrDefault(String clock, int fallbackMinutes) {
        if (clock == null) {
            return fallbackMinutes;
        }
        Matcher matcher = CLOCK_PATTERN.matcher(clock.trim());
        if (!matcher.matches()) {
            return fallbackMinutes;
        }
        return Integer.parseInt(matcher.group(1)) * 60 + Integer.parseInt(matcher.group(2));
    }

    private String formatMinutes(int totalMinutes) {
        return String.format("%02d:%02d", totalMinutes / 60, totalMinutes % 60);
    }

    private String normalizeAsciiLower(String value) {
        if (value == null) {
            return "";
        }
        return Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
