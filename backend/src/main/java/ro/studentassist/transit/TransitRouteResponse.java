package ro.studentassist.transit;

import java.util.List;

public record TransitRouteResponse(
        Coordinate origin,
        Coordinate destination,
        int directDistanceMeters,
        int walkOnlyMinutes,
        List<RouteOption> options) {
}
