package ro.studentassist.transit.dto;

import java.util.List;

/** Unique stop IDs served by a transit route across all trips and directions. */
public record RouteStops(List<Long> stopIds) {
}
