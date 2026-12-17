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

import ro.studentassist.transit.dto.RouteShape;
import ro.studentassist.transit.dto.RouteStops;
import ro.studentassist.transit.service.GtfsService;
import ro.studentassist.transit.service.TransitService;

@WebMvcTest(TransitController.class)
class TransitControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TransitService transitService;

    @MockitoBean
    private GtfsService gtfsService;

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
}
