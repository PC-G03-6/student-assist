package ro.studentassist.transit.service;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import ro.studentassist.transit.dto.RouteShape;
import ro.studentassist.transit.dto.RouteStops;

/** Parses GTFS zip archives into per-route representative shapes and unique stop IDs. */
final class GtfsParser {

    record GtfsIndex(Map<Long, List<RouteShape>> shapesByRoute, Map<Long, RouteStops> stopsByRoute) {
    }

    private record RouteDirection(Long routeId, Integer directionId) {
    }

    private record RawShapePoint(double lat, double lon, int sequence) {
    }

    private record TripsData(
            Map<String, Long> tripToRoute,
            Map<String, List<RouteDirection>> shapeIdToRouteDirs) {
    }

    private GtfsParser() {
    }

    static GtfsIndex parse(byte[] zipBytes, double simplifyToleranceMeters) throws IOException {
        TripsData tripsData = parseTripsPass(zipBytes);

        Map<String, List<RawShapePoint>> rawShapes = new HashMap<>();
        Map<Long, Set<Long>> stopsByRoute = new HashMap<>();

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entryName(entry.getName());
                if ("shapes.txt".equals(name)) {
                    readShapes(zis, tripsData.shapeIdToRouteDirs().keySet(), rawShapes);
                } else if ("stop_times.txt".equals(name)) {
                    readStopTimes(zis, tripsData.tripToRoute(), stopsByRoute);
                }
            }
        }

        Map<Long, List<RouteShape>> shapesByRoute = buildShapesByRoute(
                tripsData.shapeIdToRouteDirs(), rawShapes, simplifyToleranceMeters);

        Map<Long, RouteStops> routeStopsMap = new HashMap<>(stopsByRoute.size());
        for (Map.Entry<Long, Set<Long>> entry : stopsByRoute.entrySet()) {
            routeStopsMap.put(entry.getKey(), new RouteStops(List.copyOf(entry.getValue())));
        }

        return new GtfsIndex(Map.copyOf(shapesByRoute), Map.copyOf(routeStopsMap));
    }

    private static TripsData parseTripsPass(byte[] zipBytes) throws IOException {
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (!entry.isDirectory() && "trips.txt".equals(entryName(entry.getName()))) {
                    return readTrips(zis);
                }
            }
        }
        return new TripsData(Map.of(), Map.of());
    }

    private static TripsData readTrips(ZipInputStream zis) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(zis, StandardCharsets.UTF_8));
        Map<String, Integer> header = readHeader(reader);
        if (header == null) {
            return new TripsData(Map.of(), Map.of());
        }
        Integer routeIdx = header.get("route_id");
        Integer tripIdx = header.get("trip_id");
        Integer dirIdx = header.get("direction_id");
        Integer shapeIdx = header.get("shape_id");
        if (routeIdx == null || tripIdx == null) {
            return new TripsData(Map.of(), Map.of());
        }

        Map<String, Long> tripToRoute = new HashMap<>();
        Map<RouteDirection, Map<String, Integer>> shapeCounts = new HashMap<>();

        String line;
        while ((line = reader.readLine()) != null) {
            if (line.isBlank()) {
                continue;
            }
            List<String> cols = parseCsvLine(line);
            Long routeId = parseLong(col(cols, routeIdx));
            String tripId = col(cols, tripIdx);
            if (routeId == null || tripId == null || tripId.isBlank()) {
                continue;
            }
            tripToRoute.put(tripId, routeId);

            if (dirIdx != null && shapeIdx != null) {
                Integer directionId = parseInt(col(cols, dirIdx));
                String shapeId = col(cols, shapeIdx);
                if (directionId != null && shapeId != null && !shapeId.isBlank()) {
                    RouteDirection key = new RouteDirection(routeId, directionId);
                    shapeCounts.computeIfAbsent(key, k -> new HashMap<>()).merge(shapeId, 1, Integer::sum);
                }
            }
        }

        Map<String, List<RouteDirection>> shapeIdToRouteDirs = new HashMap<>();
        for (Map.Entry<RouteDirection, Map<String, Integer>> entry : shapeCounts.entrySet()) {
            String bestShapeId = pickMostFrequentShape(entry.getValue());
            if (bestShapeId != null) {
                shapeIdToRouteDirs.computeIfAbsent(bestShapeId, k -> new ArrayList<>()).add(entry.getKey());
            }
        }
        return new TripsData(tripToRoute, shapeIdToRouteDirs);
    }

    private static String pickMostFrequentShape(Map<String, Integer> counts) {
        String bestId = null;
        int bestCount = -1;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            int count = entry.getValue();
            if (count > bestCount || (count == bestCount && (bestId == null || entry.getKey().compareTo(bestId) < 0))) {
                bestCount = count;
                bestId = entry.getKey();
            }
        }
        return bestId;
    }

    private static void readShapes(
            ZipInputStream zis, Set<String> neededShapeIds, Map<String, List<RawShapePoint>> rawShapes)
            throws IOException {
        if (neededShapeIds.isEmpty()) {
            return;
        }
        BufferedReader reader = new BufferedReader(new InputStreamReader(zis, StandardCharsets.UTF_8));
        Map<String, Integer> header = readHeader(reader);
        if (header == null) {
            return;
        }
        Integer shapeIdx = header.get("shape_id");
        Integer latIdx = header.get("shape_pt_lat");
        Integer lonIdx = header.get("shape_pt_lon");
        Integer seqIdx = header.get("shape_pt_sequence");
        if (shapeIdx == null || latIdx == null || lonIdx == null || seqIdx == null) {
            return;
        }

        String line;
        while ((line = reader.readLine()) != null) {
            if (line.isBlank()) {
                continue;
            }
            List<String> cols = parseCsvLine(line);
            String shapeId = col(cols, shapeIdx);
            if (shapeId == null || !neededShapeIds.contains(shapeId)) {
                continue;
            }
            Double lat = parseDouble(col(cols, latIdx));
            Double lon = parseDouble(col(cols, lonIdx));
            Integer seq = parseInt(col(cols, seqIdx));
            if (lat == null || lon == null || seq == null) {
                continue;
            }
            rawShapes.computeIfAbsent(shapeId, k -> new ArrayList<>()).add(new RawShapePoint(lat, lon, seq));
        }
    }

    private static void readStopTimes(
            ZipInputStream zis, Map<String, Long> tripToRoute, Map<Long, Set<Long>> stopsByRoute) throws IOException {
        if (tripToRoute.isEmpty()) {
            return;
        }
        BufferedReader reader = new BufferedReader(new InputStreamReader(zis, StandardCharsets.UTF_8));
        Map<String, Integer> header = readHeader(reader);
        if (header == null) {
            return;
        }
        Integer tripIdx = header.get("trip_id");
        Integer stopIdx = header.get("stop_id");
        if (tripIdx == null || stopIdx == null) {
            return;
        }

        String line;
        while ((line = reader.readLine()) != null) {
            if (line.isBlank()) {
                continue;
            }
            List<String> cols = parseCsvLine(line);
            String tripId = col(cols, tripIdx);
            if (tripId == null) {
                continue;
            }
            Long routeId = tripToRoute.get(tripId);
            if (routeId == null) {
                continue;
            }
            Long stopId = parseLong(col(cols, stopIdx));
            if (stopId != null) {
                stopsByRoute.computeIfAbsent(routeId, k -> new TreeSet<>()).add(stopId);
            }
        }
    }

    private static Map<Long, List<RouteShape>> buildShapesByRoute(
            Map<String, List<RouteDirection>> shapeIdToRouteDirs,
            Map<String, List<RawShapePoint>> rawShapes,
            double simplifyToleranceMeters) {
        Map<Long, List<RouteShape>> result = new HashMap<>();
        for (Map.Entry<String, List<RouteDirection>> entry : shapeIdToRouteDirs.entrySet()) {
            List<RawShapePoint> raw = rawShapes.get(entry.getKey());
            if (raw == null || raw.isEmpty()) {
                continue;
            }
            raw.sort(Comparator.comparingInt(RawShapePoint::sequence));
            List<double[]> points = new ArrayList<>(raw.size());
            for (RawShapePoint pt : raw) {
                points.add(new double[] { pt.lat(), pt.lon() });
            }
            List<double[]> simplified = PolylineSimplifier.simplifyAndRound(points, simplifyToleranceMeters);
            for (RouteDirection rd : entry.getValue()) {
                result.computeIfAbsent(rd.routeId(), k -> new ArrayList<>())
                        .add(new RouteShape(rd.directionId(), simplified));
            }
        }
        for (Map.Entry<Long, List<RouteShape>> entry : result.entrySet()) {
            entry.getValue().sort(Comparator.comparing(RouteShape::directionId));
            entry.setValue(List.copyOf(entry.getValue()));
        }
        return result;
    }

    private static String entryName(String fullName) {
        int slash = fullName.lastIndexOf('/');
        return slash >= 0 ? fullName.substring(slash + 1) : fullName;
    }

    private static Map<String, Integer> readHeader(BufferedReader reader) throws IOException {
        String headerLine = reader.readLine();
        if (headerLine == null) {
            return null;
        }
        if (!headerLine.isEmpty() && headerLine.charAt(0) == '\uFEFF') {
            headerLine = headerLine.substring(1);
        }
        List<String> cols = parseCsvLine(headerLine);
        Map<String, Integer> map = new HashMap<>(cols.size());
        for (int i = 0; i < cols.size(); i++) {
            map.put(cols.get(i).trim(), i);
        }
        return map;
    }

    static List<String> parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(ch);
                }
            } else if (ch == '"') {
                inQuotes = true;
            } else if (ch == ',') {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        fields.add(current.toString());
        return fields;
    }

    private static String col(List<String> cols, int index) {
        return index < cols.size() ? cols.get(index).trim() : null;
    }

    private static Long parseLong(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Integer parseInt(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Double parseDouble(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
