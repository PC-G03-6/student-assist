package ro.studentassist.schedule.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ro.studentassist.schedule.dto.ScheduleSubjectDto;
import ro.studentassist.schedule.entity.GroupEntity;
import ro.studentassist.schedule.entity.ScheduleEventEntity;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Clasifică disciplinele dintr-un orar în obligatorii vs. opționale pe baza
 * semnalelor structurale din formații, frecvențe și denumiri.
 */
@Component
@RequiredArgsConstructor
public class ScheduleSubjectClassifier {

    private static final Set<String> OPTIONAL_NAME_KEYWORDS = Set.of(
            "pedagog",
            "didactic",
            "psihologia educatiei",
            "instruire asistata",
            "managementul clasei",
            "educatie fizica",
            "proiect de cercetare"
    );

    private final ScheduleConflictDetector conflictDetector;

    public List<ScheduleSubjectDto> classifySubjects(
            GroupEntity group,
            List<ScheduleEventEntity> allGroupEvents,
            List<ScheduleEventEntity> filteredEvents
    ) {
        if (filteredEvents.isEmpty()) {
            return List.of();
        }

        String groupId = group.getId();

        Map<String, List<ScheduleEventEntity>> allBySubject = new LinkedHashMap<>();
        Map<String, String> subjectNames = new LinkedHashMap<>();
        for (ScheduleEventEntity event : allGroupEvents) {
            String key = resolveSubjectKey(event);
            allBySubject.computeIfAbsent(key, ignored -> new ArrayList<>()).add(event);
            subjectNames.putIfAbsent(key, event.getSubjectName());
        }

        Map<String, List<ScheduleEventEntity>> filteredBySubject = new LinkedHashMap<>();
        for (ScheduleEventEntity event : filteredEvents) {
            String key = resolveSubjectKey(event);
            filteredBySubject.computeIfAbsent(key, ignored -> new ArrayList<>()).add(event);
            subjectNames.putIfAbsent(key, event.getSubjectName());
        }

        Map<String, Boolean> mandatoryBySubject = new LinkedHashMap<>();
        boolean anyStrongSignal = false;

        for (String key : filteredBySubject.keySet()) {
            String name = subjectNames.getOrDefault(key, key);
            List<ScheduleEventEntity> groupSubjectEvents = allBySubject.getOrDefault(key, filteredBySubject.get(key));
            if (isAlwaysOptional(key, name)) {
                mandatoryBySubject.put(key, false);
                continue;
            }
            boolean strongSignal = hasSubgroupSplit(groupSubjectEvents) || hasWeeklyGroupActivity(groupId, groupSubjectEvents);
            if (strongSignal) {
                anyStrongSignal = true;
            }
            mandatoryBySubject.put(key, strongSignal);
        }

        if (!anyStrongSignal) {
            applyConflictFreeFallback(filteredBySubject, subjectNames, mandatoryBySubject);
        }

        List<ScheduleSubjectDto> result = new ArrayList<>(filteredBySubject.size());
        for (Map.Entry<String, List<ScheduleEventEntity>> entry : filteredBySubject.entrySet()) {
            String key = entry.getKey();
            String name = subjectNames.getOrDefault(key, key);
            boolean mandatory = Boolean.TRUE.equals(mandatoryBySubject.get(key));
            List<String> eventIds = entry.getValue().stream()
                    .map(ScheduleEventEntity::getId)
                    .toList();
            result.add(new ScheduleSubjectDto(key, name, mandatory, eventIds));
        }

        result.sort(Comparator
                .comparing(ScheduleSubjectDto::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(ScheduleSubjectDto::id, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private void applyConflictFreeFallback(
            Map<String, List<ScheduleEventEntity>> filteredBySubject,
            Map<String, String> subjectNames,
            Map<String, Boolean> mandatoryBySubject
    ) {
        List<ScheduleConflictDetector.EventSlot> acceptedSlots = new ArrayList<>();
        for (Map.Entry<String, List<ScheduleEventEntity>> entry : filteredBySubject.entrySet()) {
            String key = entry.getKey();
            String name = subjectNames.getOrDefault(key, key);
            if (isAlwaysOptional(key, name)) {
                mandatoryBySubject.put(key, false);
                continue;
            }
            List<ScheduleConflictDetector.EventSlot> candidateSlots = entry.getValue().stream()
                    .map(conflictDetector::fromEntity)
                    .toList();

            boolean conflictsInternal = hasInternalOverlap(candidateSlots);
            boolean conflictsWithAccepted = candidateSlots.stream()
                    .anyMatch(candidate -> acceptedSlots.stream()
                            .anyMatch(existing -> conflictDetector.slotsConflict(candidate, existing)));

            if (!conflictsInternal && !conflictsWithAccepted) {
                mandatoryBySubject.put(key, true);
                acceptedSlots.addAll(candidateSlots);
            } else {
                mandatoryBySubject.put(key, false);
            }
        }
    }

    private boolean hasInternalOverlap(List<ScheduleConflictDetector.EventSlot> slots) {
        for (int i = 0; i < slots.size(); i++) {
            for (int j = i + 1; j < slots.size(); j++) {
                if (conflictDetector.slotsConflict(slots.get(i), slots.get(j))) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasSubgroupSplit(List<ScheduleEventEntity> events) {
        return events.stream()
                .anyMatch(event -> event.getSubgroup() != null && !event.getSubgroup().isBlank());
    }

    private boolean hasWeeklyGroupActivity(String groupId, List<ScheduleEventEntity> events) {
        return events.stream()
                .anyMatch(event -> event.getFormation() != null
                        && event.getFormation().equalsIgnoreCase(groupId)
                        && "all".equalsIgnoreCase(event.getFrequency())
                        && !"Curs".equalsIgnoreCase(event.getEventType()));
    }

    private boolean isAlwaysOptional(String subjectId, String subjectName) {
        String upperId = subjectId == null ? "" : subjectId.trim().toUpperCase(Locale.ROOT);
        if (upperId.startsWith("VDP") || upperId.startsWith("DPPD")) {
            return true;
        }
        String normalizedName = normalizeAsciiLower(subjectName);
        for (String keyword : OPTIONAL_NAME_KEYWORDS) {
            if (normalizedName.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private String resolveSubjectKey(ScheduleEventEntity event) {
        if (event.getSubjectId() != null && !event.getSubjectId().isBlank()) {
            return event.getSubjectId().trim();
        }
        return normalizeAsciiLower(event.getSubjectName());
    }

    private String normalizeAsciiLower(String input) {
        if (input == null) {
            return "";
        }
        String stripped = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return stripped.toLowerCase(Locale.ROOT).trim();
    }
}
