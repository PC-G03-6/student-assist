package ro.studentassist.schedule.service;

import org.junit.jupiter.api.Test;
import ro.studentassist.schedule.dto.ScheduleSubjectDto;
import ro.studentassist.schedule.entity.GroupEntity;
import ro.studentassist.schedule.entity.ScheduleEventEntity;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class ScheduleSubjectClassifierTest {

    private final ScheduleSubjectClassifier classifier =
            new ScheduleSubjectClassifier(new ScheduleConflictDetector());

    @Test
    void classifySubjects_detectsSubgroupSplitAndWeeklyGroupMandatoryVsOptionalAndExclusions() {
        GroupEntity group = GroupEntity.builder()
                .id("235")
                .name("235")
                .specializationId("I3")
                .year(3)
                .subgroupsCsv("235/1,235/2")
                .build();

        // Mandatory via Signal A (subgroup split)
        ScheduleEventEntity mobileCurs = event("e1", "235", null, "I3", 1, 10, 12, "all", "Curs", "MLR5023", "Programare pentru dispozitive mobile");
        ScheduleEventEntity mobileLab1 = event("e2", "235", "235/1", "235/1", 2, 8, 10, "week1", "Laborator", "MLR5023", "Programare pentru dispozitive mobile");
        ScheduleEventEntity mobileLab2 = event("e3", "235", "235/2", "235/2", 2, 10, 12, "week2", "Laborator", "MLR5023", "Programare pentru dispozitive mobile");

        // Mandatory via Signal B (weekly group-level lab)
        ScheduleEventEntity colectivLab = event("e4", "235", null, "235", 5, 16, 18, "all", "Laborator", "MLR5078", "Proiect colectiv");

        // Optional (year-level course + biweekly group lab)
        ScheduleEventEntity optCurs = event("e5", "235", null, "I3", 3, 12, 14, "all", "Curs", "MLE5153", "Roboti inteligenti");
        ScheduleEventEntity optLab = event("e6", "235", null, "235", 3, 14, 16, "week1", "Laborator", "MLE5153", "Roboti inteligenti");

        // Excluded always-optional: DPPD / Pedagogie + Proiect de cercetare (even with all-week group formation)
        ScheduleEventEntity peda = event("e7", "235", null, "235", 4, 18, 20, "all", "Seminar", "VDP3506", "Didactica informaticii");
        ScheduleEventEntity research = event("e8", "235", null, "235", 3, 18, 20, "all", "Seminar", "MLR5161", "Proiect de cercetare");

        List<ScheduleEventEntity> allEvents = List.of(
                mobileCurs, mobileLab1, mobileLab2, colectivLab, optCurs, optLab, peda, research
        );
        List<ScheduleEventEntity> filteredForSubgroup1 = List.of(
                mobileCurs, mobileLab1, colectivLab, optCurs, optLab, peda, research
        );

        Map<String, ScheduleSubjectDto> byId = classifier
                .classifySubjects(group, allEvents, filteredForSubgroup1)
                .stream()
                .collect(Collectors.toMap(ScheduleSubjectDto::id, Function.identity()));

        assertThat(byId.get("MLR5023").mandatory()).isTrue();
        assertThat(byId.get("MLR5023").eventIds()).containsExactly("e1", "e2");
        assertThat(byId.get("MLR5078").mandatory()).isTrue();
        assertThat(byId.get("MLE5153").mandatory()).isFalse();
        assertThat(byId.get("VDP3506").mandatory()).isFalse();
        assertThat(byId.get("MLR5161").mandatory()).isFalse();
    }

    @Test
    void classifySubjects_usesConflictFreeFallbackWhenNoStrongSignalPresent() {
        GroupEntity group = GroupEntity.builder()
                .id("911")
                .name("911")
                .specializationId("M1")
                .year(1)
                .subgroupsCsv("")
                .build();

        ScheduleEventEntity sub1 = event("m1", "911", null, "M1", 1, 10, 12, "all", "Curs", "M101", "Arhitecturi avansate");
        ScheduleEventEntity sub2Overlap = event("m2", "911", null, "M1", 1, 10, 12, "all", "Curs", "M102", "Sisteme distribuite");
        ScheduleEventEntity sub3Free = event("m3", "911", null, "M1", 2, 12, 14, "all", "Curs", "M103", "Invatare automata");

        List<ScheduleEventEntity> events = List.of(sub1, sub2Overlap, sub3Free);
        Map<String, ScheduleSubjectDto> byId = classifier
                .classifySubjects(group, events, events)
                .stream()
                .collect(Collectors.toMap(ScheduleSubjectDto::id, Function.identity()));

        assertThat(byId.get("M101").mandatory()).isTrue();
        assertThat(byId.get("M102").mandatory()).isFalse();
        assertThat(byId.get("M103").mandatory()).isTrue();
    }

    private ScheduleEventEntity event(
            String id,
            String groupId,
            String subgroup,
            String formation,
            int dayIndex,
            int startHour,
            int endHour,
            String frequency,
            String eventType,
            String subjectId,
            String subjectName
    ) {
        return ScheduleEventEntity.builder()
                .id(id)
                .groupId(groupId)
                .subgroup(subgroup)
                .formation(formation)
                .dayName("Luni")
                .dayIndex(dayIndex)
                .startHour(startHour)
                .endHour(endHour)
                .startTime(String.format("%02d:00", startHour))
                .endTime(String.format("%02d:00", endHour))
                .frequency(frequency)
                .frequencyLabel("saptamanal")
                .eventType(eventType)
                .subjectId(subjectId)
                .subjectName(subjectName)
                .teacherId("T1")
                .teacherName("Prof. Test")
                .roomId("C310")
                .roomName("C310")
                .build();
    }
}
