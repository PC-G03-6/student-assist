package ro.studentassist.buildings.dto;

import java.util.List;

import ro.studentassist.transit.Coordinate;
import ro.studentassist.transit.RouteOption;

public record BuildingRouteResponse(
        BuildingResponse building,
        Coordinate origin,
        int directDistanceMeters,
        int walkOnlyMinutes,
        List<RouteOption> options) {
}
