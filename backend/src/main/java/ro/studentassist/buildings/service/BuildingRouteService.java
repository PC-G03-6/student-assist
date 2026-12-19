package ro.studentassist.buildings.service;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import ro.studentassist.buildings.dto.BuildingResponse;
import ro.studentassist.buildings.dto.BuildingRouteResponse;
import ro.studentassist.buildings.model.Building;
import ro.studentassist.transit.TransitRouteResponse;
import ro.studentassist.transit.TransitRouter;

@Service
@RequiredArgsConstructor
public class BuildingRouteService {

    private final BuildingService buildingService;
    private final TransitRouter transitRouter;

    /** Finds up to three direct transit lines from the given point to the building, fastest first. */
    public BuildingRouteResponse findRoute(Long buildingId, double fromLat, double fromLon) {
        Building building = buildingService.getById(buildingId);
        TransitRouteResponse route = transitRouter.findRoute(
                fromLat, fromLon, building.getLatitude(), building.getLongitude());

        return new BuildingRouteResponse(
                BuildingResponse.from(building),
                route.origin(),
                route.directDistanceMeters(),
                route.walkOnlyMinutes(),
                route.options());
    }
}
