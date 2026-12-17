package ro.studentassist.schedule.seed;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import ro.studentassist.schedule.config.ScheduleProperties;
import ro.studentassist.schedule.service.ScheduleService;

/**
 * Încarcă automat snapshot-ul JSON al orarului la pornirea aplicației
 * dacă baza de date SQLite nu conține încă date de orar.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduleSeedLoader implements ApplicationRunner {

    private final ScheduleService scheduleService;
    private final ScheduleProperties properties;

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.isSeedEnabled()) {
            return;
        }
        try {
            scheduleService.loadSeedData(properties.getSeedResource());
        } catch (RuntimeException ex) {
            log.warn("Nu s-a putut încărca seed-ul orarului din '{}': {}",
                    properties.getSeedResource(), ex.getMessage(), ex);
        }
    }
}
