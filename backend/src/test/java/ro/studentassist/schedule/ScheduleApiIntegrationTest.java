package ro.studentassist.schedule;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ro.studentassist.schedule.entity.ScheduleEventEntity;
import ro.studentassist.schedule.repository.GroupRepository;
import ro.studentassist.schedule.repository.RoomRepository;
import ro.studentassist.schedule.repository.ScheduleEventRepository;
import ro.studentassist.schedule.repository.SpecializationRepository;
import ro.studentassist.schedule.service.ScheduleService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.in;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "tranzy.base-url=https://api.tranzy.ai/v1/opendata",
        "tranzy.api-key=test-key",
        "tranzy.api-key-header=X-API-KEY",
        "tranzy.agency-id=2",
        "tranzy.vehicles-cache-ttl=20s",
        "tranzy.static-cache-ttl=30m",
        "gtfs.feed-url=https://external.gtfs.ro/cluj/CLUJ.zip",
        "gtfs.cache-ttl=24h",
        "gtfs.simplify-tolerance-meters=5.0",
        "gtfs.preload-on-startup=false"
})
@AutoConfigureMockMvc
class ScheduleApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ScheduleService scheduleService;

    @Autowired
    private SpecializationRepository specializationRepository;

    @Autowired
    private GroupRepository groupRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private ScheduleEventRepository scheduleEventRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void seedDataIsLoadedIdempotentlyOnStartup() {
        assertThat(specializationRepository.count()).isEqualTo(1);
        assertThat(groupRepository.count()).isEqualTo(7);
        assertThat(roomRepository.count()).isEqualTo(103);
        assertThat(scheduleEventRepository.count()).isEqualTo(280);

        assertThat(scheduleService.loadSeedData("seed/schedule-seed.json")).isFalse();
    }

    @Test
    void getSpecializationsAndGroups_returnSeededDataAndSupportFieldFallback() throws Exception {
        mockMvc.perform(get("/api/specializations")
                        .param("degree", "licenta")
                        .param("year", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("I3"))
                .andExpect(jsonPath("$[0].field").value("Informatica"));

        mockMvc.perform(get("/api/groups")
                        .param("specialization", "I3")
                        .param("year", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7))
                .andExpect(jsonPath("$[0].id").value("231"))
                .andExpect(jsonPath("$[0].subgroups[0]").value("231/1"))
                .andExpect(jsonPath("$[0].subgroups[1]").value("231/2"));

        mockMvc.perform(get("/api/groups")
                        .param("specialization", "Informatica")
                        .param("year", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7))
                .andExpect(jsonPath("$[0].id").value("231"));
    }

    @Test
    void getSchedule_filtersBySubgroupFrequencyDayAndType() throws Exception {
        mockMvc.perform(get("/api/schedule").param("group", "231"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.group.id").value("231"))
                .andExpect(jsonPath("$.specialization.id").value("I3"))
                .andExpect(jsonPath("$.totalEvents").isNumber())
                .andExpect(jsonPath("$.events[0].room.buildingName").isNotEmpty());

        mockMvc.perform(get("/api/schedule")
                        .param("group", "231")
                        .param("subgroup", "231/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events[*].subgroup", not(hasItem("231/2"))))
                .andExpect(jsonPath("$.events[*].subgroup", hasItem(nullValue())))
                .andExpect(jsonPath("$.events[*].subgroup", hasItem("231/1")))
                .andExpect(jsonPath("$.subjects").isArray())
                .andExpect(jsonPath("$.subjects[?(@.id == 'MLR5023')].mandatory", hasItem(true)))
                .andExpect(jsonPath("$.subjects[?(@.id == 'MLR5077')].mandatory", hasItem(true)))
                .andExpect(jsonPath("$.subjects[?(@.id == 'MLR5078')].mandatory", hasItem(true)))
                .andExpect(jsonPath("$.subjects[?(@.id == 'MLR5012')].mandatory", hasItem(true)))
                .andExpect(jsonPath("$.subjects[?(@.id == 'MLE5153')].mandatory", hasItem(false)))
                .andExpect(jsonPath("$.subjects[?(@.id == 'MLR5048')].mandatory", hasItem(false)));

        mockMvc.perform(get("/api/schedule")
                        .param("group", "231")
                        .param("frequency", "week1")
                        .param("day", "Marti"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events[*].day", everyItem(in(List.of("Marti")))))
                .andExpect(jsonPath("$.events[*].frequency", everyItem(in(List.of("all", "week1")))))
                .andExpect(jsonPath("$.events[*].frequency", not(hasItem("week2"))));

        mockMvc.perform(get("/api/schedule")
                        .param("group", "231")
                        .param("day", "2")
                        .param("type", "Curs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events[*].dayIndex", everyItem(in(List.of(2)))))
                .andExpect(jsonPath("$.events[*].type", everyItem(in(List.of("Curs")))));
    }

    @Test
    void getSchedule_returnsNotFoundAndBadRequestOnInvalidRequests() throws Exception {
        mockMvc.perform(get("/api/schedule").param("group", "9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Group '9999' not found"));

        mockMvc.perform(get("/api/schedule")
                        .param("group", "231")
                        .param("frequency", "invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").exists());

        mockMvc.perform(get("/api/schedule")
                        .param("group", "231")
                        .param("day", "invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void validateAndPersonalScheduleLifecycle_detectsOverlapsAndPersistsInSqlite() throws Exception {
        List<ScheduleEventEntity> events231 = scheduleEventRepository
                .findByGroupIdOrderByDayIndexAscStartHourAsc("231");

        // Joi la 14:00 există mai multe cursuri opționale suprapuse în seed
        List<ScheduleEventEntity> joi14 = events231.stream()
                .filter(e -> Integer.valueOf(4).equals(e.getDayIndex()) && Integer.valueOf(14).equals(e.getStartHour()))
                .toList();
        assertThat(joi14.size()).isGreaterThanOrEqualTo(2);

        String overlapBody = """
                {
                  "groupId": "231",
                  "subgroup": "231/1",
                  "selectedEventIds": ["%s", "%s"]
                }
                """.formatted(joi14.get(0).getId(), joi14.get(1).getId());

        mockMvc.perform(post("/api/schedule/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(overlapBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.conflicts.length()").value(1));

        // Selectăm un curs Joi 14:00 și unul Luni 08:00 (Seminar LFTC) -> fără suprapunere
        ScheduleEventEntity luni8 = events231.stream()
                .filter(e -> Integer.valueOf(1).equals(e.getDayIndex())
                        && Integer.valueOf(8).equals(e.getStartHour())
                        && "Seminar".equals(e.getEventType()))
                .findFirst()
                .orElseThrow();

        String validBody = """
                {
                  "groupId": "231",
                  "subgroup": "231/1",
                  "selectedEventIds": ["%s", "%s"]
                }
                """.formatted(luni8.getId(), joi14.get(0).getId());

        mockMvc.perform(post("/api/schedule/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.totalSelected").value(2))
                .andExpect(jsonPath("$.conflicts.length()").value(0));

        // Autentificare demo
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "alex.popescu@stud.ubbcluj.ro",
                                  "password": "student123"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode loginJson = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        String accessToken = loginJson.get("accessToken").asString();

        mockMvc.perform(get("/api/schedule/my")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(false));

        // Respinge suprapunerile cu 409 Conflict
        mockMvc.perform(put("/api/schedule/my")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(overlapBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.conflicts.length()").value(1));

        // Salvează selecția validă
        mockMvc.perform(put("/api/schedule/my")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.group.id").value("231"))
                .andExpect(jsonPath("$.subgroup").value("231/1"))
                .andExpect(jsonPath("$.totalEvents").value(2));

        mockMvc.perform(get("/api/schedule/my")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.totalEvents").value(2));

        mockMvc.perform(delete("/api/schedule/my")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/schedule/my")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(false));
    }
}
