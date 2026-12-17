package ro.studentassist.schedule.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ro.studentassist.auth.AuthContext;
import ro.studentassist.auth.AuthenticatedUser;
import ro.studentassist.auth.exception.UnauthorizedException;
import ro.studentassist.schedule.dto.GroupDto;
import ro.studentassist.schedule.dto.PersonalScheduleResponseDto;
import ro.studentassist.schedule.dto.ScheduleConflictDto;
import ro.studentassist.schedule.dto.ScheduleEventDto;
import ro.studentassist.schedule.dto.ScheduleResponseDto;
import ro.studentassist.schedule.dto.ScheduleValidationResponse;
import ro.studentassist.schedule.dto.SpecializationDto;
import ro.studentassist.schedule.exception.GroupNotFoundException;
import ro.studentassist.schedule.exception.InvalidScheduleQueryException;
import ro.studentassist.schedule.exception.ScheduleConflictException;
import ro.studentassist.schedule.exception.ScheduleSyncInProgressException;
import ro.studentassist.schedule.scraper.ScraperSyncResult;
import ro.studentassist.schedule.service.ScheduleService;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ScheduleController.class)
class ScheduleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ScheduleService scheduleService;

    @MockitoBean
    private AuthContext authContext;

    @BeforeEach
    void stubAuth() {
        AuthenticatedUser demoUser = new AuthenticatedUser(
                "me", "alex.popescu@stud.ubbcluj.ro", "Alex Popescu",
                "fmi", "UBB FMI", "Informatica Romana", "Anul 3", "231");
        when(authContext.requireUser(any())).thenReturn(demoUser);
    }

    @Test
    void getSpecializations_returnsFilteredList() throws Exception {
        SpecializationDto spec = new SpecializationDto(
                "I3",
                "Informatică - linia de studiu română",
                "Informatica",
                "romana",
                "licenta",
                3
        );
        when(scheduleService.getSpecializations("licenta", 3, "romana")).thenReturn(List.of(spec));

        mockMvc.perform(get("/api/specializations")
                        .param("degree", "licenta")
                        .param("year", "3")
                        .param("language", "romana"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("I3"))
                .andExpect(jsonPath("$[0].name").value("Informatică - linia de studiu română"))
                .andExpect(jsonPath("$[0].field").value("Informatica"))
                .andExpect(jsonPath("$[0].language").value("romana"))
                .andExpect(jsonPath("$[0].degree").value("licenta"))
                .andExpect(jsonPath("$[0].year").value(3));
    }

    @Test
    void getGroups_forwardsFiltersAndSerializesSubgroups() throws Exception {
        GroupDto group = new GroupDto("231", "Grupa 231", "I3", 3, List.of("231/1", "231/2"));
        when(scheduleService.getGroups("I3", 3, "licenta")).thenReturn(List.of(group));

        mockMvc.perform(get("/api/groups")
                        .param("specialization", "I3")
                        .param("year", "3")
                        .param("degree", "licenta"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("231"))
                .andExpect(jsonPath("$[0].name").value("Grupa 231"))
                .andExpect(jsonPath("$[0].specializationId").value("I3"))
                .andExpect(jsonPath("$[0].year").value(3))
                .andExpect(jsonPath("$[0].subgroups[0]").value("231/1"))
                .andExpect(jsonPath("$[0].subgroups[1]").value("231/2"));
    }

    @Test
    void getSchedule_serializesApiScheduleResponse() throws Exception {
        GroupDto group = new GroupDto("231", "Grupa 231", "I3", 3, List.of("231/1", "231/2"));
        SpecializationDto spec = new SpecializationDto(
                "I3",
                "Informatică - linia de studiu română",
                "Informatica",
                "romana",
                "licenta",
                3
        );
        ScheduleEventDto event = new ScheduleEventDto(
                "13972d52bceeb39c26ae63fb29f9744c3c28fdb6af400cfd4a06f02b9424f6bd",
                "231",
                null,
                "231",
                "Luni",
                1,
                8,
                10,
                "08:00",
                "10:00",
                "all",
                "săptămânal",
                "Seminar",
                new ScheduleEventDto.SubjectRef("MLR5023", "Limbaje formale si tehnici de compilare"),
                new ScheduleEventDto.TeacherRef("poio1", "Drd. POP Ioan Daniel"),
                new ScheduleEventDto.RoomRef("7-I", "7/I", "Clădirea Centrală UBB", "Str. Mihail Kogălniceanu, nr. 1")
        );
        ScheduleResponseDto response = new ScheduleResponseDto(group, spec, 1, List.of(event));

        when(scheduleService.getScheduleForGroup("231", null, null, null, null)).thenReturn(response);

        mockMvc.perform(get("/api/schedule").param("group", "231"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.group.id").value("231"))
                .andExpect(jsonPath("$.specialization.id").value("I3"))
                .andExpect(jsonPath("$.totalEvents").value(1))
                .andExpect(jsonPath("$.events[0].day").value("Luni"))
                .andExpect(jsonPath("$.events[0].type").value("Seminar"))
                .andExpect(jsonPath("$.events[0].subject.id").value("MLR5023"))
                .andExpect(jsonPath("$.events[0].teacher.id").value("poio1"))
                .andExpect(jsonPath("$.events[0].room.id").value("7-I"))
                .andExpect(jsonPath("$.events[0].room.buildingName").value("Clădirea Centrală UBB"));
    }

    @Test
    void getSchedule_returnsBadRequestWhenGroupParamIsMissing() throws Exception {
        mockMvc.perform(get("/api/schedule"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void getSchedule_returnsNotFoundWhenGroupDoesNotExist() throws Exception {
        when(scheduleService.getScheduleForGroup("999", null, null, null, null))
                .thenThrow(new GroupNotFoundException("999"));

        mockMvc.perform(get("/api/schedule").param("group", "999"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Group '999' not found"));
    }

    @Test
    void getSchedule_returnsBadRequestOnInvalidQueryFilter() throws Exception {
        when(scheduleService.getScheduleForGroup("231", null, "bad", null, null))
                .thenThrow(new InvalidScheduleQueryException("Invalid 'frequency' value 'bad'"));

        mockMvc.perform(get("/api/schedule")
                        .param("group", "231")
                        .param("frequency", "bad"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Invalid 'frequency' value 'bad'"));
    }

    @Test
    void syncSchedule_returnsResultAndHandlesConflict() throws Exception {
        ScraperSyncResult result = new ScraperSyncResult("2026-1", 1, 7, 280, 103, List.of());
        when(scheduleService.syncSchedule(List.of("I3"))).thenReturn(result);

        mockMvc.perform(post("/api/schedule/sync").param("specializations", "I3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configurationId").value("2026-1"))
                .andExpect(jsonPath("$.eventsSynced").value(280));

        when(scheduleService.syncSchedule(null))
                .thenThrow(new ScheduleSyncInProgressException("A schedule sync is already running"));

        mockMvc.perform(post("/api/schedule/sync"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("A schedule sync is already running"));
    }

    @Test
    void validateSchedule_returnsValidationResult() throws Exception {
        ScheduleConflictDto conflict = new ScheduleConflictDto(
                "e1", "Curs A", "Curs", "e2", "Curs B", "Curs",
                "Joi", "14:00 - 16:00", "14:00 - 16:00",
                "Suprapunere Joi (14:00 - 16:00): Curs A (Curs) cu Curs B (Curs)"
        );
        when(scheduleService.validateSchedule(any()))
                .thenReturn(new ScheduleValidationResponse(false, 2, List.of(conflict)));

        mockMvc.perform(post("/api/schedule/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "groupId": "231",
                                  "subgroup": "231/1",
                                  "selectedEventIds": ["e1", "e2"]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.totalSelected").value(2))
                .andExpect(jsonPath("$.conflicts[0].firstEventId").value("e1"))
                .andExpect(jsonPath("$.conflicts[0].secondEventId").value("e2"));
    }

    @Test
    void myScheduleEndpoints_requireAuthAndHandleConflictAndPersistence() throws Exception {
        when(authContext.requireUser(null))
                .thenThrow(new UnauthorizedException("Autentificarea este necesara"));

        mockMvc.perform(get("/api/schedule/my"))
                .andExpect(status().isUnauthorized());

        when(scheduleService.getPersonalSchedule("me"))
                .thenReturn(new PersonalScheduleResponseDto(false, null, null, null, List.of(), 0, List.of()));

        mockMvc.perform(get("/api/schedule/my").header("Authorization", "Bearer token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(false));

        ScheduleConflictDto conflict = new ScheduleConflictDto(
                "e1", "Curs A", "Curs", "e2", "Curs B", "Curs",
                "Joi", "14:00 - 16:00", "14:00 - 16:00",
                "Suprapunere Joi (14:00 - 16:00): Curs A (Curs) cu Curs B (Curs)"
        );
        when(scheduleService.savePersonalSchedule(eq("me"), any()))
                .thenThrow(new ScheduleConflictException(List.of(conflict)));

        mockMvc.perform(put("/api/schedule/my")
                        .header("Authorization", "Bearer token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "groupId": "231",
                                  "subgroup": "231/1",
                                  "selectedEventIds": ["e1", "e2"]
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.conflicts[0].firstEventId").value("e1"));

        mockMvc.perform(delete("/api/schedule/my").header("Authorization", "Bearer token"))
                .andExpect(status().isNoContent());
        verify(scheduleService).deletePersonalSchedule("me");
    }
}
