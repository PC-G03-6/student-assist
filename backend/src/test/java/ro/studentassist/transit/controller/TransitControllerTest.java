package ro.studentassist.transit.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ro.studentassist.transit.Coordinate;
import ro.studentassist.transit.RouteOption;
import ro.studentassist.transit.StopRef;
import ro.studentassist.transit.TransitRouteResponse;
import ro.studentassist.transit.dto.RouteShape;
import ro.studentassist.transit.dto.RouteStops;
import ro.studentassist.transit.service.GtfsService;
import ro.studentassist.transit.service.TransitRouteService;
import ro.studentassist.transit.service.TransitService;

@WebMvcTest(TransitController.class)
class TransitControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TransitService transitService;

    @MockitoBean
    private GtfsService gtfsService;

    @MockitoBean
    private TransitRouteService transitRouteService;

    @Test
    void getRouteShapes_returnsShapesWithoutRouteIdInJson() throws Exception {
        when(gtfsService.getShapesForRoute(25L)).thenReturn(List.of(
                new RouteShape(0, List.of(new double[] { 46.7712, 23.595 }, new double[] { 46.7715, 23.5958 })),
                new RouteShape(1, List.of(new double[] { 46.7715, 23.5958 }, new double[] { 46.7712, 23.595 }))));

        mockMvc.perform(get("/api/transit/25/shapes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].routeId").doesNotExist())
                .andExpect(jsonPath("$[0].directionId").value(0))
                .andExpect(jsonPath("$[0].points[0][0]").value(46.7712))
                .andExpect(jsonPath("$[0].points[0][1]").value(23.595))
                .andExpect(jsonPath("$[1].directionId").value(1));
    }

    @Test
    void getRouteStops_returnsStopIdsWithoutRouteIdInJson() throws Exception {
        when(gtfsService.getStopsForRoute(25L)).thenReturn(new RouteStops(List.of(101L, 102L, 103L)));

        mockMvc.perform(get("/api/transit/25/stops"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.routeId").doesNotExist())
                .andExpect(jsonPath("$.stopIds[0]").value(101))
                .andExpect(jsonPath("$.stopIds[1]").value(102))
                .andExpect(jsonPath("$.stopIds[2]").value(103));
    }

    @Test
    void getRoute_returnsTransitOptionsForCoordinates() throws Exception {
        RouteOption option = new RouteOption(
                70L,
                "35",
                "Zorilor - Gara",
                3,
                0,
                "Gara",
                new StopRef(1L, "Hasdeu", 46.7662, 23.5754, 40),
                new StopRef(2L, "Horea", 46.7748, 23.5873, 55),
                1,
                3,
                5,
                1,
                9,
                true,
                "850",
                List.of(new Coordinate(46.7662, 23.5754), new Coordinate(46.7748, 23.5873)));

        TransitRouteResponse response = new TransitRouteResponse(
                new Coordinate(46.7662, 23.5754),
                new Coordinate(46.77481, 23.5873),
                1317,
                23,
                List.of(option));

        when(transitRouteService.findRoute(46.7662, 23.5754, 46.77481, 23.5873)).thenReturn(response);

        mockMvc.perform(get("/api/transit/route")
                        .param("fromLat", "46.7662")
                        .param("fromLon", "23.5754")
                        .param("toLat", "46.77481")
                        .param("toLon", "23.5873"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.origin.latitude").value(46.7662))
                .andExpect(jsonPath("$.destination.latitude").value(46.77481))
                .andExpect(jsonPath("$.directDistanceMeters").value(1317))
                .andExpect(jsonPath("$.walkOnlyMinutes").value(23))
                .andExpect(jsonPath("$.options.length()").value(1))
                .andExpect(jsonPath("$.options[0].routeShortName").value("35"));
    }

    @Test
    void getRoute_rejectsOutOfRangeCoordinates() throws Exception {
        mockMvc.perform(get("/api/transit/route")
                        .param("fromLat", "46.7662")
                        .param("fromLon", "23.5754")
                        .param("toLat", "95.0")
                        .param("toLon", "23.5873"))
                .andExpect(status().isBadRequest());
    }
}
