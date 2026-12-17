package ro.studentassist.transit.client;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.springframework.stereotype.Component;

import ro.studentassist.transit.config.GtfsProperties;
import ro.studentassist.transit.exception.UpstreamException;

@Component
public class GtfsClient {

    private final HttpClient httpClient;
    private final URI feedUri;

    public GtfsClient(GtfsProperties properties) {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.feedUri = URI.create(properties.feedUrl());
    }

    /** Downloads the static GTFS zip archive from the configured feed URL. */
    public byte[] fetchFeedZip() {
        HttpRequest request = HttpRequest.newBuilder(feedUri)
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();
        try {
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            int status = response.statusCode();
            if (status < 200 || status >= 300) {
                throw new UpstreamException(status, "GTFS feed returned status " + status, null);
            }
            return response.body();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new UpstreamException(0, "Interrupted while downloading GTFS feed", ex);
        } catch (IOException ex) {
            throw new UpstreamException(0, "GTFS feed is unreachable", ex);
        }
    }
}
