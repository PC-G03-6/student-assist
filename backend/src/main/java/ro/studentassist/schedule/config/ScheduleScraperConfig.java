package ro.studentassist.schedule.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Configurație internă a modulului {@code schedule} pentru activarea proprietăților scraper-ului
 * și a execuției programate a joburilor de sincronizare.
 */
@Configuration
@EnableScheduling
@EnableConfigurationProperties(ScheduleProperties.class)
public class ScheduleScraperConfig {
}
