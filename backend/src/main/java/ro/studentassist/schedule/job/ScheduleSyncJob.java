package ro.studentassist.schedule.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ro.studentassist.schedule.config.ScheduleProperties;
import ro.studentassist.schedule.exception.ScheduleSyncInProgressException;
import ro.studentassist.schedule.scraper.ScraperSyncResult;
import ro.studentassist.schedule.service.ScheduleService;

import java.util.concurrent.CompletableFuture;

/**
 * Job programat pentru reîmprospătarea periodică a orarului UBB FMI în baza de date SQLite.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduleSyncJob {

    private final ScheduleService scheduleService;
    private final ScheduleProperties properties;

    @Scheduled(
            cron = "${studentassist.schedule.sync-cron:0 0 3 * * *}",
            zone = "${studentassist.schedule.sync-zone:Europe/Bucharest}"
    )
    public void syncSchedulePeriodically() {
        if (!properties.isSyncEnabled()) {
            return;
        }
        try {
            ScraperSyncResult result = scheduleService.syncSchedule(null);
            log.info("Sincronizare programată finalizată ({}): {} specializări, {} grupe, {} evenimente.",
                    result.configurationId(),
                    result.specializationsSynced(),
                    result.groupsSynced(),
                    result.eventsSynced());
        } catch (ScheduleSyncInProgressException ex) {
            log.info("Sincronizarea programată a orarului a fost omisă: {}", ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("Sincronizarea programată a orarului a eșuat: {}", ex.getMessage(), ex);
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void syncOnStartupIfEnabled() {
        if (!properties.isSyncEnabled() || !properties.isSyncOnStartup()) {
            return;
        }
        CompletableFuture.runAsync(this::syncSchedulePeriodically);
    }
}
