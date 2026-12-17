package ro.studentassist.transit.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

@Validated
@ConfigurationProperties(prefix = "gtfs")
public record GtfsProperties(
        @NotBlank String feedUrl,
        @NotNull Duration cacheTtl,
        @PositiveOrZero double simplifyToleranceMeters,
        boolean preloadOnStartup) {
}
