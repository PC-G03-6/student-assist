package ro.studentassist.transit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ro.studentassist.transit.RouteOption;
import ro.studentassist.transit.TransitRouteResponse;
import ro.studentassist.transit.dto.Stop;
import ro.studentassist.transit.dto.TransitRoute;
import ro.studentassist.transit.dto.Vehicle;
import ro.studentassist.transit.routing.GeoUtils;
import ro.studentassist.transit.routing.RoutePattern;
import ro.studentassist.transit.routing.RoutePatternIndex;

class TransitRouteServiceTest {

    private TransitService transitService;
    private RoutePatternIndex routePatternIndex;
    private TransitRouteService transitRouteService;

    @BeforeEach
    void setUp() {
        transitService = mock(TransitService.class);
        routePatternIndex = mock(RoutePatternIndex.class);
        transitRouteService = new TransitRouteService(transitService, routePatternIndex);
    }

    @Test
    void findRoute_returnsFastestDirectOptionsWithLiveAndAssumedWait() {
        // Straight-line corridor from south (46.760) to north (46.780) along lon 23.587
        double[] lats = { 46.760, 46.766, 46.770, 46.775, 46.780 };
        double[] lons = { 23.587, 23.587, 23.587, 23.587, 23.587 };
        double[] cumulative = buildCumulative(lats, lons);

        RoutePattern fastLivePattern = new RoutePattern(10L, 0, "shape_10", "Gara", lats, lons, cumulative);
        RoutePattern slowAssumedPattern = new RoutePattern(20L, 0, "shape_20", "Centru", lats, lons, cumulative);
        RoutePattern wrongDirectionPattern = new RoutePattern(
                30L, 1, "shape_30", "Zorilor",
                new double[] { 46.780, 46.775, 46.770, 46.766, 46.760 },
                lons,
                buildCumulative(new double[] { 46.780, 46.775, 46.770, 46.766, 46.760 }, lons));

        Stop originStop = new Stop(1L, "Hasdeu Sud", null, 46.766, 23.587, 0, "1");
        Stop destStop = new Stop(2L, "Meron Horea", null, 46.775, 23.587, 0, "2");

        // Active vehicle on route 10 direction 0, positioned before originStop (~668 m away -> 3 min arrival)
        Vehicle liveVehicle = new Vehicle("v1", "850", 46.760, 23.587, null, 3, null, null, 5.0, 10L, "10_0");
        // Vehicle on wrong direction should be ignored for route 20
        Vehicle wrongDirVehicle = new Vehicle("v2", "900", 46.760, 23.587, null, 3, null, null, 5.0, 20L, "20_1");

        when(transitService.getStops()).thenReturn(List.of(originStop, destStop));
        when(transitService.getActiveVehicles()).thenReturn(List.of(liveVehicle, wrongDirVehicle));
        when(transitService.getRoutes()).thenReturn(List.of(
                new TransitRoute(10L, 2L, "35", "Zorilor - Gara", "FF0000", 3, ""),
                new TransitRoute(20L, 2L, "24B", "Unirii - Vivo", "0000FF", 3, ""),
                new TransitRoute(30L, 2L, "9", "Gara - Manastur", "00FF00", 3, "")));
        when(routePatternIndex.getPatterns()).thenReturn(
                List.of(slowAssumedPattern, wrongDirectionPattern, fastLivePattern));

        TransitRouteResponse response = transitRouteService.findRoute(46.7661, 23.5871, 46.7748, 23.5873);

        assertEquals(2, response.options().size());
        RouteOption first = response.options().get(0);
        RouteOption second = response.options().get(1);

        assertEquals("35", first.routeShortName());
        assertTrue(first.liveEstimate());
        assertEquals("850", first.vehicleLabel());
        assertEquals(1L, first.boardStop().stopId());
        assertEquals(2L, first.alightStop().stopId());

        assertEquals("24B", second.routeShortName());
        assertFalse(second.liveEstimate());
        assertNull(second.vehicleLabel());
        assertTrue(first.totalMinutes() <= second.totalMinutes());
    }

    @Test
    void findRoute_returnsEmptyOptionsWhenNoPatternConnectsOriginAndDestination() {
        double[] lats = { 46.760, 46.765 };
        double[] lons = { 23.580, 23.580 };
        RoutePattern distantPattern = new RoutePattern(
                10L, 0, "shape_10", "Elsewhere", lats, lons, buildCumulative(lats, lons));

        Stop farStopA = new Stop(1L, "Far A", null, 46.760, 23.580, 0, "1");
        Stop farStopB = new Stop(2L, "Far B", null, 46.765, 23.580, 0, "2");

        when(transitService.getStops()).thenReturn(List.of(farStopA, farStopB));
        when(transitService.getActiveVehicles()).thenReturn(List.of());
        when(transitService.getRoutes()).thenReturn(List.of());
        when(routePatternIndex.getPatterns()).thenReturn(List.of(distantPattern));

        TransitRouteResponse response = transitRouteService.findRoute(46.775, 23.620, 46.780, 23.625);

        assertTrue(response.options().isEmpty());
        assertTrue(response.directDistanceMeters() > 0);
        assertTrue(response.walkOnlyMinutes() > 0);
    }

    private static double[] buildCumulative(double[] lats, double[] lons) {
        double[] cumulative = new double[lats.length];
        for (int i = 1; i < lats.length; i++) {
            cumulative[i] = cumulative[i - 1]
                    + GeoUtils.distanceMeters(lats[i - 1], lons[i - 1], lats[i], lons[i]);
        }
        return cumulative;
    }
}
