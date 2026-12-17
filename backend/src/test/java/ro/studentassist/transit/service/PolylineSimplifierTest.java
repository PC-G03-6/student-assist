package ro.studentassist.transit.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class PolylineSimplifierTest {

    @Test
    void simplifyAndRound_removesCollinearPointsAndPreservesCorner() {
        List<double[]> input = List.of(
                new double[] { 46.7700012, 23.5900012 },
                new double[] { 46.7705000, 23.5900000 }, // collinear within <1m
                new double[] { 46.7710000, 23.5900000 }, // sharp 90-degree corner
                new double[] { 46.7710000, 23.5950000 }, // collinear on east-west leg
                new double[] { 46.7710000, 23.5990000 });

        List<double[]> result = PolylineSimplifier.simplifyAndRound(input, 5.0);

        assertEquals(3, result.size());
        assertArrayEquals(new double[] { 46.77, 23.59 }, result.get(0), 1e-6);
        assertArrayEquals(new double[] { 46.771, 23.59 }, result.get(1), 1e-6);
        assertArrayEquals(new double[] { 46.771, 23.599 }, result.get(2), 1e-6);
    }

    @Test
    void simplifyAndRound_roundsToFiveDecimalsForSmallPolylines() {
        List<double[]> input = List.of(
                new double[] { 46.77123456, 23.59567891 },
                new double[] { 46.77298765, 23.59612349 });

        List<double[]> result = PolylineSimplifier.simplifyAndRound(input, 5.0);

        assertEquals(2, result.size());
        assertArrayEquals(new double[] { 46.77123, 23.59568 }, result.get(0), 1e-6);
        assertArrayEquals(new double[] { 46.77299, 23.59612 }, result.get(1), 1e-6);
    }
}
