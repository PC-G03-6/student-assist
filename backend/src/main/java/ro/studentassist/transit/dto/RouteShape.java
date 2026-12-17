package ro.studentassist.transit.dto;

import java.util.List;

/** Representative simplified polyline for one direction of a transit route. */
public record RouteShape(Integer directionId, List<double[]> points) {
}
