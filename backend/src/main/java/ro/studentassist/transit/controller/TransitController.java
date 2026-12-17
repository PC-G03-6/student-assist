package ro.studentassist.transit.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import ro.studentassist.transit.dto.RouteShape;
import ro.studentassist.transit.dto.RouteStops;
import ro.studentassist.transit.dto.Stop;
import ro.studentassist.transit.dto.TransitRoute;
import ro.studentassist.transit.dto.Vehicle;
import ro.studentassist.transit.service.GtfsService;
import ro.studentassist.transit.service.TransitService;

@RestController
@RequestMapping("/api/transit")
@RequiredArgsConstructor
public class TransitController {

    private final TransitService transitService;
    private final GtfsService gtfsService;

    /** Returns all transit stops. */
    @GetMapping("/stops")
    public List<Stop> getStops() {
        return transitService.getStops();
    }

    /** Returns all transit routes. */
    @GetMapping("/routes")
    public List<TransitRoute> getRoutes() {
        return transitService.getRoutes();
    }

    /** Returns live vehicle positions, optionally limited to vehicles with a recent update and a route. */
    @GetMapping("/vehicles")
    public List<Vehicle> getVehicles(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return activeOnly ? transitService.getActiveVehicles() : transitService.getVehicles();
    }

    /** Returns simplified representative shapes (per direction) for a transit route. */
    @GetMapping("/{route}/shapes")
    public List<RouteShape> getRouteShapes(@PathVariable("route") Long routeId) {
        return gtfsService.getShapesForRoute(routeId);
    }

    /** Returns all unique stop IDs served by a transit route across both directions. */
    @GetMapping("/{route}/stops")
    public RouteStops getRouteStops(@PathVariable("route") Long routeId) {
        return gtfsService.getStopsForRoute(routeId);
    }
}
