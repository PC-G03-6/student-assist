package ro.studentassist.schedule.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;
import ro.studentassist.schedule.dto.CustomEventSlotRequest;
import ro.studentassist.schedule.dto.GroupDto;
import ro.studentassist.schedule.dto.PersonalScheduleResponseDto;
import ro.studentassist.schedule.dto.SavePersonalScheduleRequest;
import ro.studentassist.schedule.dto.ScheduleConflictDto;
import ro.studentassist.schedule.dto.ScheduleEventDto;
import ro.studentassist.schedule.dto.ScheduleResponseDto;
import ro.studentassist.schedule.dto.ScheduleSubjectDto;
import ro.studentassist.schedule.dto.ScheduleValidationResponse;
import ro.studentassist.schedule.dto.SpecializationDto;
import ro.studentassist.schedule.dto.ValidateScheduleRequest;
import ro.studentassist.schedule.entity.GroupEntity;
import ro.studentassist.schedule.entity.RoomEntity;
import ro.studentassist.schedule.entity.ScheduleEventEntity;
import ro.studentassist.schedule.entity.SpecializationEntity;
import ro.studentassist.schedule.entity.UserSchedulePreferenceEntity;
import ro.studentassist.schedule.exception.GroupNotFoundException;
import ro.studentassist.schedule.exception.InvalidScheduleQueryException;
import ro.studentassist.schedule.exception.ScheduleConflictException;
import ro.studentassist.schedule.exception.ScheduleSyncInProgressException;
import ro.studentassist.schedule.repository.GroupRepository;
import ro.studentassist.schedule.repository.ScheduleEventRepository;
import ro.studentassist.schedule.repository.SpecializationRepository;
import ro.studentassist.schedule.repository.UserSchedulePreferenceRepository;
import ro.studentassist.schedule.scraper.ScraperSyncResult;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Implementarea serviciului principal de interogare și sincronizare a orarului UBB FMI.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScheduleServiceImpl implements ScheduleService {

    private static final Map<String, Integer> DAY_NAME_TO_INDEX = Map.of(
            "luni", 1,
            "marti", 2,
            "miercuri", 3,
            "joi", 4,
            "vineri", 5,
            "sambata", 6,
            "duminica", 7
    );

    private static final Map<String, String> TYPE_CANONICAL_MAP = Map.of(
            "curs", "Curs",
            "course", "Curs",
            "seminar", "Seminar",
            "laborator", "Laborator",
            "lab", "Laborator"
    );

    private static final Comparator<ScheduleEventEntity> EVENT_ORDER = Comparator
            .comparing(ScheduleEventEntity::getDayIndex, Comparator.nullsLast(Integer::compareTo))
            .thenComparing(ScheduleEventEntity::getStartHour, Comparator.nullsLast(Integer::compareTo))
            .thenComparing(ScheduleEventEntity::getEndHour, Comparator.nullsLast(Integer::compareTo))
            .thenComparing(ScheduleEventEntity::getSubjectName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
            .thenComparing(ScheduleEventEntity::getFormation, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
            .thenComparing(ScheduleEventEntity::getId, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));

    private final SpecializationRepository specializationRepository;
    private final GroupRepository groupRepository;
    private final ScheduleEventRepository scheduleEventRepository;
    private final UserSchedulePreferenceRepository preferenceRepository;
    private final SchedulePersistenceService persistenceService;
    private final ScheduleScraperService scraperService;
    private final ScheduleConflictDetector conflictDetector;
    private final ScheduleSubjectClassifier subjectClassifier;
    private final ObjectMapper objectMapper;
    private final ResourceLoader resourceLoader;

    private final AtomicBoolean syncInProgress = new AtomicBoolean(false);

    @Override
    public List<SpecializationDto> getSpecializations(String degree, Integer year, String language) {
        validateYear(year);
        String trimmedDegree = trimToNull(degree);
        String normalizedLanguage = normalizeAsciiLower(language);

        List<SpecializationEntity> candidates = querySpecializations(trimmedDegree, year);

        return candidates.stream()
                .filter(spec -> normalizedLanguage == null
                        || normalizeAsciiLower(spec.getLanguage()) != null
                        && normalizeAsciiLower(spec.getLanguage()).equals(normalizedLanguage))
                .sorted(Comparator
                        .comparing(SpecializationEntity::getDegree, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                        .thenComparing(SpecializationEntity::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                        .thenComparing(SpecializationEntity::getYear, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(SpecializationEntity::getId, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .map(SpecializationDto::from)
                .toList();
    }

    @Override
    public List<GroupDto> getGroups(String specialization, Integer year, String degree) {
        validateYear(year);
        String trimmedSpec = trimToNull(specialization);
        String trimmedDegree = trimToNull(degree);

        List<GroupEntity> groups;
        if (trimmedSpec != null) {
            groups = findGroupsForSpecializationQuery(trimmedSpec, year, trimmedDegree);
        } else if (trimmedDegree != null) {
            List<SpecializationEntity> specs = querySpecializations(trimmedDegree, year);
            if (specs.isEmpty()) {
                groups = List.of();
            } else {
                List<String> specIds = specs.stream().map(SpecializationEntity::getId).toList();
                groups = year != null
                        ? groupRepository.findBySpecializationIdInAndYearOrderByIdAsc(specIds, year)
                        : groupRepository.findBySpecializationIdInOrderByIdAsc(specIds);
            }
        } else if (year != null) {
            groups = groupRepository.findByYearOrderByIdAsc(year);
        } else {
            groups = groupRepository.findAllByOrderByIdAsc();
        }

        return groups.stream()
                .map(GroupDto::from)
                .toList();
    }

    @Override
    public ScheduleResponseDto getScheduleForGroup(
            String groupId,
            String subgroup,
            String frequency,
            String day,
            String type
    ) {
        GroupEntity group = resolveGroupOrThrow(groupId, "group");
        SpecializationDto specialization = resolveSpecializationDto(group);

        String trimmedSubgroup = trimToNull(subgroup);
        String targetFrequency = parseFrequencyFilter(frequency);
        Integer targetDayIndex = parseDayFilter(day);
        String targetType = parseTypeFilter(type);

        List<ScheduleEventEntity> allGroupEvents = scheduleEventRepository
                .findByGroupIdOrderByDayIndexAscStartHourAsc(group.getId());

        List<ScheduleEventEntity> filteredEntities = allGroupEvents.stream()
                .filter(event -> matchesSubgroup(event, group.getId(), trimmedSubgroup))
                .filter(event -> matchesFrequency(event, targetFrequency))
                .filter(event -> targetDayIndex == null || Objects.equals(event.getDayIndex(), targetDayIndex))
                .filter(event -> targetType == null || targetType.equalsIgnoreCase(event.getEventType()))
                .sorted(EVENT_ORDER)
                .toList();

        List<ScheduleEventDto> events = filteredEntities.stream()
                .map(ScheduleEventDto::from)
                .toList();
        List<ScheduleSubjectDto> subjects = subjectClassifier.classifySubjects(group, allGroupEvents, filteredEntities);

        return new ScheduleResponseDto(GroupDto.from(group), specialization, events.size(), events, subjects);
    }

    @Override
    public ScheduleValidationResponse validateSchedule(ValidateScheduleRequest request) {
        GroupEntity group = resolveGroupOrThrow(request.groupId(), "groupId");
        String trimmedSubgroup = trimToNull(request.subgroup());
        List<ScheduleEventEntity> selectedEntities = resolveSelectedEventsForGroup(
                group, trimmedSubgroup, request.selectedEventIds());

        List<ScheduleConflictDetector.EventSlot> slots = new ArrayList<>();
        for (ScheduleEventEntity entity : selectedEntities) {
            slots.add(conflictDetector.fromEntity(entity));
        }
        if (request.customEvents() != null) {
            for (CustomEventSlotRequest custom : request.customEvents()) {
                if (custom != null) {
                    slots.add(conflictDetector.fromCustomSlot(custom));
                }
            }
        }

        List<ScheduleConflictDto> conflicts = conflictDetector.findConflicts(slots);
        return new ScheduleValidationResponse(conflicts.isEmpty(), slots.size(), conflicts);
    }

    @Override
    public PersonalScheduleResponseDto getPersonalSchedule(String userId) {
        String trimmedUserId = trimToNull(userId);
        if (trimmedUserId == null) {
            return unconfiguredPersonalSchedule();
        }
        UserSchedulePreferenceEntity pref = preferenceRepository.findById(trimmedUserId).orElse(null);
        if (pref == null) {
            return unconfiguredPersonalSchedule();
        }

        GroupEntity group = groupRepository.findById(pref.getGroupId())
                .or(() -> groupRepository.findFirstByIdIgnoreCase(pref.getGroupId()))
                .orElse(null);
        if (group == null) {
            return unconfiguredPersonalSchedule();
        }

        return buildPersonalScheduleResponse(group, pref.getSubgroup(), pref.getSelectedEventIdsList());
    }

    @Override
    public PersonalScheduleResponseDto savePersonalSchedule(String userId, SavePersonalScheduleRequest request) {
        String trimmedUserId = trimToNull(userId);
        if (trimmedUserId == null) {
            throw new InvalidScheduleQueryException("Authenticated user id is required");
        }
        GroupEntity group = resolveGroupOrThrow(request.groupId(), "groupId");
        String trimmedSubgroup = trimToNull(request.subgroup());

        List<ScheduleEventEntity> selectedEntities = resolveSelectedEventsForGroup(
                group, trimmedSubgroup, request.selectedEventIds());
        if (selectedEntities.isEmpty()) {
            throw new InvalidScheduleQueryException("At least one schedule activity must be selected");
        }

        List<ScheduleConflictDetector.EventSlot> slots = selectedEntities.stream()
                .map(conflictDetector::fromEntity)
                .toList();
        List<ScheduleConflictDto> conflicts = conflictDetector.findConflicts(slots);
        if (!conflicts.isEmpty()) {
            throw new ScheduleConflictException(conflicts);
        }

        List<String> normalizedIds = selectedEntities.stream()
                .map(ScheduleEventEntity::getId)
                .toList();

        UserSchedulePreferenceEntity pref = UserSchedulePreferenceEntity.builder()
                .userId(trimmedUserId)
                .specializationId(group.getSpecializationId())
                .groupId(group.getId())
                .subgroup(trimmedSubgroup)
                .updatedAtEpochMs(System.currentTimeMillis())
                .build();
        pref.setSelectedEventIdsList(normalizedIds);
        preferenceRepository.save(pref);

        return buildPersonalScheduleResponse(group, trimmedSubgroup, normalizedIds);
    }

    @Override
    public void deletePersonalSchedule(String userId) {
        String trimmedUserId = trimToNull(userId);
        if (trimmedUserId != null && preferenceRepository.existsById(trimmedUserId)) {
            preferenceRepository.deleteById(trimmedUserId);
        }
    }

    private PersonalScheduleResponseDto unconfiguredPersonalSchedule() {
        return new PersonalScheduleResponseDto(false, null, null, null, List.of(), 0, List.of());
    }

    private PersonalScheduleResponseDto buildPersonalScheduleResponse(
            GroupEntity group,
            String subgroup,
            List<String> selectedEventIds
    ) {
        String trimmedSubgroup = trimToNull(subgroup);
        Set<String> idSet = new LinkedHashSet<>(selectedEventIds);
        List<ScheduleEventEntity> matched = scheduleEventRepository
                .findByGroupIdOrderByDayIndexAscStartHourAsc(group.getId())
                .stream()
                .filter(event -> matchesSubgroup(event, group.getId(), trimmedSubgroup))
                .filter(event -> idSet.contains(event.getId()))
                .sorted(EVENT_ORDER)
                .toList();

        List<String> persistedIds = matched.stream().map(ScheduleEventEntity::getId).toList();
        List<ScheduleEventDto> eventDtos = matched.stream().map(ScheduleEventDto::from).toList();

        return new PersonalScheduleResponseDto(
                true,
                GroupDto.from(group),
                resolveSpecializationDto(group),
                trimmedSubgroup,
                persistedIds,
                eventDtos.size(),
                eventDtos
        );
    }

    private GroupEntity resolveGroupOrThrow(String groupId, String paramName) {
        String trimmedGroupId = trimToNull(groupId);
        if (trimmedGroupId == null) {
            throw new InvalidScheduleQueryException("Query parameter '" + paramName + "' must not be blank");
        }
        return groupRepository.findById(trimmedGroupId)
                .or(() -> groupRepository.findFirstByIdIgnoreCase(trimmedGroupId))
                .orElseThrow(() -> new GroupNotFoundException(trimmedGroupId));
    }

    private SpecializationDto resolveSpecializationDto(GroupEntity group) {
        return specializationRepository.findById(group.getSpecializationId())
                .map(SpecializationDto::from)
                .orElseGet(() -> new SpecializationDto(
                        group.getSpecializationId(),
                        group.getSpecializationId(),
                        group.getSpecializationId(),
                        "romana",
                        "licenta",
                        group.getYear()
                ));
    }

    private List<ScheduleEventEntity> resolveSelectedEventsForGroup(
            GroupEntity group,
            String subgroup,
            List<String> requestedIds
    ) {
        if (requestedIds == null || requestedIds.isEmpty()) {
            return List.of();
        }
        Map<String, ScheduleEventEntity> availableById = new LinkedHashMap<>();
        scheduleEventRepository.findByGroupIdOrderByDayIndexAscStartHourAsc(group.getId()).stream()
                .filter(event -> matchesSubgroup(event, group.getId(), subgroup))
                .forEach(event -> availableById.put(event.getId(), event));

        List<ScheduleEventEntity> resolved = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String rawId : requestedIds) {
            String id = trimToNull(rawId);
            if (id == null || !seen.add(id)) {
                continue;
            }
            ScheduleEventEntity entity = availableById.get(id);
            if (entity == null) {
                throw new InvalidScheduleQueryException(
                        "Schedule event '" + id + "' does not belong to group '" + group.getId()
                                + (subgroup != null ? "' / subgroup '" + subgroup + "'" : "'"));
            }
            resolved.add(entity);
        }
        return resolved;
    }

    @Override
    public ScraperSyncResult syncSchedule(List<String> specializationIds) {
        if (!syncInProgress.compareAndSet(false, true)) {
            throw new ScheduleSyncInProgressException("A schedule sync is already running");
        }
        try {
            List<String> cleaned = specializationIds == null
                    ? List.of()
                    : specializationIds.stream()
                    .filter(Objects::nonNull)
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();

            if (cleaned.isEmpty()) {
                return scraperService.scrapeAndSaveAll();
            }
            return scraperService.scrapeAndSaveSpecializations(cleaned);
        } finally {
            syncInProgress.set(false);
        }
    }

    @Override
    public boolean loadSeedData(String resourcePath) {
        String trimmedPath = trimToNull(resourcePath);
        if (trimmedPath == null) {
            return false;
        }
        String location = hasProtocolPrefix(trimmedPath) ? trimmedPath : "classpath:" + trimmedPath;
        Resource resource = resourceLoader.getResource(location);
        if (!resource.exists()) {
            log.warn("Fișierul de seed '{}' nu există; se omite încărcarea inițială.", location);
            return false;
        }

        SeedPayload payload;
        try (InputStream is = resource.getInputStream()) {
            payload = objectMapper.readValue(is, SeedPayload.class);
        } catch (IOException ex) {
            throw new UncheckedIOException("Nu s-a putut citi fișierul de seed '" + location + "'", ex);
        }

        if (payload == null) {
            return false;
        }

        String configId = payload.metadata() != null ? trimToNull(payload.metadata().configurationId()) : null;

        List<RoomEntity> rooms = payload.rooms() == null
                ? List.of()
                : payload.rooms().stream()
                .filter(Objects::nonNull)
                .map(r -> RoomEntity.builder()
                        .id(r.id())
                        .name(defaultIfBlank(r.name(), r.id()))
                        .buildingName(defaultIfBlank(r.buildingName(), "Campus UBB"))
                        .address(defaultIfBlank(r.address(), "Cluj-Napoca"))
                        .details(r.details())
                        .build())
                .toList();

        List<SpecializationEntity> specs = payload.specializations() == null
                ? List.of()
                : payload.specializations().stream()
                .filter(Objects::nonNull)
                .map(s -> SpecializationEntity.builder()
                        .id(s.id())
                        .name(s.name())
                        .field(s.field())
                        .language(s.language())
                        .degree(s.degree())
                        .year(s.year())
                        .configurationId(configId)
                        .build())
                .toList();

        List<GroupEntity> groups = payload.groups() == null
                ? List.of()
                : payload.groups().stream()
                .filter(Objects::nonNull)
                .map(g -> {
                    GroupEntity entity = GroupEntity.builder()
                            .id(g.id())
                            .name(g.name())
                            .specializationId(g.specializationId())
                            .year(g.year())
                            .configurationId(configId)
                            .build();
                    entity.setSubgroupsList(g.subgroups());
                    return entity;
                })
                .toList();

        List<ScheduleEventEntity> events = payload.events() == null
                ? List.of()
                : payload.events().stream()
                .filter(Objects::nonNull)
                .map(e -> ScheduleEventEntity.builder()
                        .id(e.id())
                        .groupId(e.groupId())
                        .subgroup(trimToNull(e.subgroup()))
                        .formation(e.formation())
                        .dayName(e.day())
                        .dayIndex(e.dayIndex())
                        .startHour(e.startHour())
                        .endHour(e.endHour())
                        .startTime(e.startTime())
                        .endTime(e.endTime())
                        .frequency(e.frequency())
                        .frequencyLabel(defaultIfBlank(e.frequencyLabel(), "săptămânal"))
                        .eventType(e.type())
                        .subjectId(e.subject() != null ? e.subject().id() : "UNKNOWN_SUBJECT")
                        .subjectName(e.subject() != null ? e.subject().name() : "UNKNOWN_SUBJECT")
                        .teacherId(e.teacher() != null ? e.teacher().id() : "UNKNOWN_TEACHER")
                        .teacherName(e.teacher() != null ? e.teacher().name() : "UNKNOWN_TEACHER")
                        .roomId(e.room() != null ? e.room().id() : "N/A")
                        .roomName(e.room() != null ? e.room().name() : "N/A")
                        .buildingName(e.room() != null ? defaultIfBlank(e.room().buildingName(), "Campus UBB") : "Campus UBB")
                        .roomAddress(e.room() != null ? defaultIfBlank(e.room().address(), "Cluj-Napoca") : "Cluj-Napoca")
                        .configurationId(configId)
                        .build())
                .toList();

        boolean inserted = persistenceService.saveSeedData(rooms, specs, groups, events);
        if (inserted) {
            log.info("Seed-ul orarului a fost încărcat din '{}': {} specializări, {} grupe, {} săli, {} evenimente.",
                    location, specs.size(), groups.size(), rooms.size(), events.size());
        }
        return inserted;
    }

    private List<SpecializationEntity> querySpecializations(String degree, Integer year) {
        if (degree != null && year != null) {
            return specializationRepository.findByDegreeIgnoreCaseAndYear(degree, year);
        }
        if (degree != null) {
            return specializationRepository.findByDegreeIgnoreCase(degree);
        }
        if (year != null) {
            return specializationRepository.findByYear(year);
        }
        return specializationRepository.findAll();
    }

    private List<GroupEntity> findGroupsForSpecializationQuery(String specQuery, Integer year, String degree) {
        List<GroupEntity> exactGroups = year != null
                ? groupRepository.findBySpecializationIdIgnoreCaseAndYearOrderByIdAsc(specQuery, year)
                : groupRepository.findBySpecializationIdIgnoreCaseOrderByIdAsc(specQuery);

        if (!exactGroups.isEmpty()) {
            if (degree == null) {
                return exactGroups;
            }
            return exactGroups.stream()
                    .filter(g -> specializationRepository.findById(g.getSpecializationId())
                            .map(s -> degree.equalsIgnoreCase(s.getDegree()))
                            .orElse(false))
                    .toList();
        }

        String normalizedQuery = normalizeAsciiLower(specQuery);
        if (normalizedQuery == null) {
            return List.of();
        }

        List<String> matchingSpecIds = querySpecializations(degree, year).stream()
                .filter(spec -> containsNormalized(spec.getId(), normalizedQuery)
                        || containsNormalized(spec.getField(), normalizedQuery)
                        || containsNormalized(spec.getName(), normalizedQuery))
                .map(SpecializationEntity::getId)
                .toList();

        if (matchingSpecIds.isEmpty()) {
            return List.of();
        }

        return year != null
                ? groupRepository.findBySpecializationIdInAndYearOrderByIdAsc(matchingSpecIds, year)
                : groupRepository.findBySpecializationIdInOrderByIdAsc(matchingSpecIds);
    }

    private boolean matchesSubgroup(ScheduleEventEntity event, String groupId, String requestedSubgroup) {
        if (requestedSubgroup == null) {
            return true;
        }
        String eventSubgroup = trimToNull(event.getSubgroup());
        if (eventSubgroup == null) {
            return true;
        }
        return eventSubgroup.equalsIgnoreCase(requestedSubgroup)
                || eventSubgroup.equalsIgnoreCase(groupId + "/" + requestedSubgroup);
    }

    private boolean matchesFrequency(ScheduleEventEntity event, String targetFrequency) {
        if (targetFrequency == null || "all".equals(targetFrequency)) {
            return true;
        }
        String eventFreq = trimToNull(event.getFrequency());
        return "all".equalsIgnoreCase(eventFreq) || targetFrequency.equalsIgnoreCase(eventFreq);
    }

    private void validateYear(Integer year) {
        if (year != null && (year < 1 || year > 6)) {
            throw new InvalidScheduleQueryException("Query parameter 'year' must be between 1 and 6");
        }
    }

    private String parseFrequencyFilter(String frequency) {
        String normalized = normalizeAsciiLower(frequency);
        if (normalized == null || "all".equals(normalized)) {
            return null;
        }
        if ("week1".equals(normalized) || "s1".equals(normalized)) {
            return "week1";
        }
        if ("week2".equals(normalized) || "s2".equals(normalized)) {
            return "week2";
        }
        throw new InvalidScheduleQueryException(
                "Invalid 'frequency' value '" + frequency + "'. Expected one of: all, week1, week2, s1, s2");
    }

    private Integer parseDayFilter(String day) {
        String normalized = normalizeAsciiLower(day);
        if (normalized == null) {
            return null;
        }
        if (normalized.matches("[1-7]")) {
            return Integer.parseInt(normalized);
        }
        Integer idx = DAY_NAME_TO_INDEX.get(normalized);
        if (idx != null) {
            return idx;
        }
        throw new InvalidScheduleQueryException(
                "Invalid 'day' value '" + day + "'. Expected 1..7 or Romanian weekday name");
    }

    private String parseTypeFilter(String type) {
        String normalized = normalizeAsciiLower(type);
        if (normalized == null) {
            return null;
        }
        String canonical = TYPE_CANONICAL_MAP.get(normalized);
        if (canonical != null) {
            return canonical;
        }
        throw new InvalidScheduleQueryException(
                "Invalid 'type' value '" + type + "'. Expected one of: Curs, Seminar, Laborator");
    }

    private boolean containsNormalized(String candidate, String normalizedQuery) {
        String normalizedCandidate = normalizeAsciiLower(candidate);
        return normalizedCandidate != null && normalizedCandidate.contains(normalizedQuery);
    }

    private String normalizeAsciiLower(String value) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            return null;
        }
        return Normalizer.normalize(trimmed, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String defaultIfBlank(String value, String fallback) {
        String trimmed = trimToNull(value);
        return trimmed != null ? trimmed : fallback;
    }

    private boolean hasProtocolPrefix(String path) {
        return path.startsWith("classpath:") || path.startsWith("file:") || path.startsWith("http:") || path.startsWith("https:");
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SeedPayload(
            SeedMetadata metadata,
            List<SeedSpecialization> specializations,
            List<SeedGroup> groups,
            List<SeedRoom> rooms,
            List<SeedEvent> events
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SeedMetadata(String configurationId) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SeedSpecialization(
            String id,
            String name,
            String field,
            String language,
            String degree,
            Integer year
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SeedGroup(
            String id,
            String name,
            String specializationId,
            Integer year,
            List<String> subgroups
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SeedRoom(
            String id,
            String name,
            String buildingName,
            String address,
            String details
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SeedEvent(
            String id,
            String groupId,
            String subgroup,
            String formation,
            String day,
            Integer dayIndex,
            Integer startHour,
            Integer endHour,
            String startTime,
            String endTime,
            String frequency,
            String frequencyLabel,
            String type,
            SeedSubject subject,
            SeedTeacher teacher,
            SeedRoom room
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SeedSubject(String id, String name) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SeedTeacher(String id, String name) {
    }
}
