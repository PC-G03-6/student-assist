package ro.studentassist.transit;

public record StopRef(
        Long stopId,
        String stopName,
        double latitude,
        double longitude,
        int walkMeters) {
}
