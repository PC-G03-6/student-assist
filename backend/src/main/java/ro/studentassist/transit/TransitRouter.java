package ro.studentassist.transit;

public interface TransitRouter {

    /** Finds up to three direct transit lines between two coordinate pairs, fastest first. */
    TransitRouteResponse findRoute(double fromLat, double fromLon, double toLat, double toLon);
}
