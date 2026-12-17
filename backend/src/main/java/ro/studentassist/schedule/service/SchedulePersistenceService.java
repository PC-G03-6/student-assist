package ro.studentassist.schedule.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.studentassist.schedule.entity.GroupEntity;
import ro.studentassist.schedule.entity.RoomEntity;
import ro.studentassist.schedule.entity.ScheduleEventEntity;
import ro.studentassist.schedule.entity.SpecializationEntity;
import ro.studentassist.schedule.repository.GroupRepository;
import ro.studentassist.schedule.repository.RoomRepository;
import ro.studentassist.schedule.repository.ScheduleEventRepository;
import ro.studentassist.schedule.repository.SpecializationRepository;
import ro.studentassist.schedule.scraper.ParsedStudyLine;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Serviciu responsabil strict de persistența tranzacțională în SQLite a datelor extrase de scraper.
 * Separat de apelurile HTTP pentru a nu ține blocaje pe SQLite în timpul descărcărilor.
 */
@Service
@RequiredArgsConstructor
public class SchedulePersistenceService {

    private final RoomRepository roomRepository;
    private final SpecializationRepository specializationRepository;
    private final GroupRepository groupRepository;
    private final ScheduleEventRepository scheduleEventRepository;

    @Transactional
    public void saveRooms(List<RoomEntity> rooms) {
        if (rooms != null && !rooms.isEmpty()) {
            roomRepository.saveAll(rooms);
        }
    }

    @Transactional
    public void saveSpecializations(List<SpecializationEntity> specializations) {
        if (specializations != null && !specializations.isEmpty()) {
            specializationRepository.saveAll(specializations);
        }
    }

    @Transactional
    public void saveStudyLineResult(ParsedStudyLine parsed) {
        if (parsed == null) {
            return;
        }

        List<GroupEntity> groups = parsed.groups();
        if (groups != null && !groups.isEmpty()) {
            groupRepository.saveAll(groups);
            List<String> groupIds = groups.stream().map(GroupEntity::getId).toList();
            scheduleEventRepository.deleteByGroupIdIn(groupIds);
        }

        List<ScheduleEventEntity> events = parsed.events();
        if (events != null && !events.isEmpty()) {
            scheduleEventRepository.saveAll(events);
        }
    }

    /**
     * Salvează tranzacțional datele inițiale de seed dacă tabelele de orar sunt goale.
     * Deduplică înregistrările după ID pentru a evita erorile de cheie primară duplicată.
     */
    @Transactional
    public boolean saveSeedData(
            List<RoomEntity> rooms,
            List<SpecializationEntity> specializations,
            List<GroupEntity> groups,
            List<ScheduleEventEntity> events
    ) {
        if (scheduleEventRepository.count() > 0
                || groupRepository.count() > 0
                || specializationRepository.count() > 0) {
            return false;
        }

        List<RoomEntity> uniqueRooms = deduplicateById(rooms, RoomEntity::getId);
        List<SpecializationEntity> uniqueSpecs = deduplicateById(specializations, SpecializationEntity::getId);
        List<GroupEntity> uniqueGroups = deduplicateById(groups, GroupEntity::getId);
        List<ScheduleEventEntity> uniqueEvents = deduplicateById(events, ScheduleEventEntity::getId);

        if (!uniqueRooms.isEmpty()) {
            roomRepository.saveAll(uniqueRooms);
        }
        if (!uniqueSpecs.isEmpty()) {
            specializationRepository.saveAll(uniqueSpecs);
        }
        if (!uniqueGroups.isEmpty()) {
            groupRepository.saveAll(uniqueGroups);
        }
        if (!uniqueEvents.isEmpty()) {
            scheduleEventRepository.saveAll(uniqueEvents);
        }
        return true;
    }

    private <T> List<T> deduplicateById(List<T> items, Function<T, String> idExtractor) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        Map<String, T> byId = new LinkedHashMap<>();
        for (T item : items) {
            if (item == null) {
                continue;
            }
            String id = idExtractor.apply(item);
            if (id != null && !id.isBlank()) {
                byId.put(id, item);
            }
        }
        return List.copyOf(byId.values());
    }
}
