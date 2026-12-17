package ro.studentassist.transit.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;

import ro.studentassist.transit.dto.RouteShape;
import ro.studentassist.transit.dto.RouteStops;

class GtfsParserTest {

    @Test
    void parse_selectsMostFrequentShapeSortsPointsAndDeduplicatesStops() throws IOException {
        // Put stop_times.txt and shapes.txt BEFORE trips.txt to match CLUJ.zip entry order.
        byte[] zipBytes = buildZip(
                "stop_times.txt",
                """
                        trip_id,arrival_time,departure_time,stop_id,stop_sequence
                        t1,08:00:00,08:00:00,101,0
                        t1,08:05:00,08:05:00,102,1
                        t2,09:00:00,09:00:00,102,0
                        t2,09:05:00,09:05:00,103,1
                        t3,10:00:00,10:00:00,103,0
                        t3,10:05:00,10:05:00,104,1
                        other_trip,11:00:00,11:00:00,999,0
                        """,
                "shapes.txt",
                """
                        shape_id,shape_pt_lat,shape_pt_lon,shape_pt_sequence
                        s_main,46.7720001,23.5920001,2
                        s_main,46.7700001,23.5900001,0
                        s_main,46.7710001,23.5910001,1
                        s_rare,46.8000000,23.6000000,0
                        s_rare,46.8100000,23.6100000,1
                        s_back,46.7720000,23.5920000,0
                        s_back,46.7700000,23.5900000,1
                        """,
                "trips.txt",
                """
                        route_id,service_id,trip_id,trip_headsign,direction_id,shape_id
                        25,LV,t1,"P-ta Mihai Viteazul, Nord",0,s_main
                        25,LV,t2,"P-ta Mihai Viteazul, Nord",0,s_main
                        25,LV,t_rare,"Deviated",0,s_rare
                        25,LV,t3,"Bucium",1,s_back
                        """);

        GtfsParser.GtfsIndex index = GtfsParser.parse(zipBytes, 5.0);

        List<RouteShape> shapes = index.shapesByRoute().get(25L);
        assertNotNull(shapes);
        assertEquals(2, shapes.size());

        RouteShape dir0 = shapes.get(0);
        assertEquals(0, dir0.directionId());
        assertEquals(2, dir0.points().size()); // middle point is collinear on diagonal
        assertArrayEquals(new double[] { 46.77, 23.59 }, dir0.points().get(0), 1e-6);
        assertArrayEquals(new double[] { 46.772, 23.592 }, dir0.points().get(1), 1e-6);

        RouteShape dir1 = shapes.get(1);
        assertEquals(1, dir1.directionId());
        assertEquals(2, dir1.points().size());

        RouteStops stops = index.stopsByRoute().get(25L);
        assertNotNull(stops);
        assertEquals(List.of(101L, 102L, 103L, 104L), stops.stopIds());
    }

    private static byte[] buildZip(String... nameAndContents) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            for (int i = 0; i < nameAndContents.length; i += 2) {
                zos.putNextEntry(new ZipEntry(nameAndContents[i]));
                zos.write(nameAndContents[i + 1].getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
        }
        return baos.toByteArray();
    }
}
