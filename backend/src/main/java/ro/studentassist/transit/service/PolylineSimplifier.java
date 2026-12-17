package ro.studentassist.transit.service;

import java.util.ArrayList;
import java.util.List;

/** Simplifies GPS polylines with Douglas-Peucker (meter tolerance) and rounds coordinates to 5 decimal places. */
final class PolylineSimplifier {

    private static final double METERS_PER_DEGREE = 111_320.0;
    private static final double ROUND_SCALE = 100_000.0;

    private PolylineSimplifier() {
    }

    static List<double[]> simplifyAndRound(List<double[]> points, double toleranceMeters) {
        if (points.isEmpty()) {
            return List.of();
        }
        if (points.size() <= 2 || toleranceMeters <= 0) {
            return roundAll(points);
        }

        boolean[] keep = new boolean[points.size()];
        keep[0] = true;
        keep[points.size() - 1] = true;
        douglasPeucker(points, 0, points.size() - 1, toleranceMeters, keep);

        List<double[]> result = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            if (keep[i]) {
                result.add(roundPoint(points.get(i)));
            }
        }
        return result;
    }

    private static void douglasPeucker(
            List<double[]> points, int start, int end, double toleranceMeters, boolean[] keep) {
        if (end - start <= 1) {
            return;
        }
        double[] a = points.get(start);
        double[] b = points.get(end);
        double maxDistance = -1.0;
        int maxIndex = -1;

        for (int i = start + 1; i < end; i++) {
            double distance = perpendicularDistanceMeters(points.get(i), a, b);
            if (distance > maxDistance) {
                maxDistance = distance;
                maxIndex = i;
            }
        }

        if (maxDistance > toleranceMeters && maxIndex != -1) {
            keep[maxIndex] = true;
            douglasPeucker(points, start, maxIndex, toleranceMeters, keep);
            douglasPeucker(points, maxIndex, end, toleranceMeters, keep);
        }
    }

    private static double perpendicularDistanceMeters(double[] p, double[] a, double[] b) {
        double cosLat = Math.cos(Math.toRadians(a[0]));
        double bx = (b[1] - a[1]) * cosLat * METERS_PER_DEGREE;
        double by = (b[0] - a[0]) * METERS_PER_DEGREE;
        double px = (p[1] - a[1]) * cosLat * METERS_PER_DEGREE;
        double py = (p[0] - a[0]) * METERS_PER_DEGREE;

        double lenSq = bx * bx + by * by;
        if (lenSq == 0.0) {
            return Math.hypot(px, py);
        }
        double t = Math.max(0.0, Math.min(1.0, (px * bx + py * by) / lenSq));
        double projX = t * bx;
        double projY = t * by;
        return Math.hypot(px - projX, py - projY);
    }

    private static List<double[]> roundAll(List<double[]> points) {
        List<double[]> rounded = new ArrayList<>(points.size());
        for (double[] point : points) {
            rounded.add(roundPoint(point));
        }
        return rounded;
    }

    private static double[] roundPoint(double[] point) {
        return new double[] { round5(point[0]), round5(point[1]) };
    }

    private static double round5(double value) {
        return Math.round(value * ROUND_SCALE) / ROUND_SCALE;
    }
}
