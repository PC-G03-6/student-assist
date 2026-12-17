package ro.studentassist.transit.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;
import ro.studentassist.config.TimedCache;
import ro.studentassist.transit.client.GtfsClient;
import ro.studentassist.transit.config.GtfsProperties;
import ro.studentassist.transit.dto.RouteShape;
import ro.studentassist.transit.dto.RouteStops;

@Slf4j
@Service
public class GtfsService {

    private final GtfsClient gtfsClient;
    private final GtfsProperties properties;
    private final TimedCache<GtfsParser.GtfsIndex> index;

    public GtfsService(GtfsClient gtfsClient, GtfsProperties properties) {
        this.gtfsClient = gtfsClient;
        this.properties = properties;
        this.index = new TimedCache<>(properties.cacheTtl(), this::loadIndex);
    }

    /** Warms the GTFS cache in the background on startup without blocking application boot. */
    @EventListener(ApplicationReadyEvent.class)
    public void preloadOnStartup() {
        if (!properties.preloadOnStartup()) {
            return;
        }
        CompletableFuture.runAsync(() -> {
            try {
                index.get();
                log.info("GTFS static feed preloaded");
            } catch (RuntimeException ex) {
                log.warn("GTFS preload failed, will retry on demand", ex);
            }
        });
    }

    /** Returns simplified representative shapes (per direction) for the given route. */
    public List<RouteShape> getShapesForRoute(Long routeId) {
        return index.get().shapesByRoute().getOrDefault(routeId, List.of());
    }

    /** Returns all unique stop IDs served by the given route across all trips and directions. */
    public RouteStops getStopsForRoute(Long routeId) {
        return index.get().stopsByRoute().getOrDefault(routeId, new RouteStops(List.of()));
    }

    private GtfsParser.GtfsIndex loadIndex() {
        byte[] zipBytes = gtfsClient.fetchFeedZip();
        try {
            return GtfsParser.parse(zipBytes, properties.simplifyToleranceMeters());
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to parse GTFS zip feed", ex);
        }
    }
}
