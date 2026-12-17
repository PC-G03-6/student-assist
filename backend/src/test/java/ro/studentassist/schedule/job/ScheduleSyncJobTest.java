package ro.studentassist.schedule.job;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ro.studentassist.schedule.config.ScheduleProperties;
import ro.studentassist.schedule.exception.ScheduleSyncInProgressException;
import ro.studentassist.schedule.scraper.ScraperSyncResult;
import ro.studentassist.schedule.service.ScheduleService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScheduleSyncJobTest {

    @Mock
    private ScheduleService scheduleService;

    @Test
    void syncSchedulePeriodically_invokesSyncWhenEnabled() {
        ScheduleProperties properties = new ScheduleProperties();
        properties.setSyncEnabled(true);
        ScheduleSyncJob job = new ScheduleSyncJob(scheduleService, properties);

        when(scheduleService.syncSchedule(null))
                .thenReturn(new ScraperSyncResult("2026-1", 1, 7, 280, 103, List.of()));

        job.syncSchedulePeriodically();

        verify(scheduleService).syncSchedule(null);
    }

    @Test
    void syncSchedulePeriodically_skipsWhenDisabled() {
        ScheduleProperties properties = new ScheduleProperties();
        properties.setSyncEnabled(false);
        ScheduleSyncJob job = new ScheduleSyncJob(scheduleService, properties);

        job.syncSchedulePeriodically();

        verify(scheduleService, never()).syncSchedule(null);
    }

    @Test
    void syncSchedulePeriodically_swallowsSyncInProgressAndRuntimeExceptions() {
        ScheduleProperties properties = new ScheduleProperties();
        properties.setSyncEnabled(true);
        ScheduleSyncJob job = new ScheduleSyncJob(scheduleService, properties);

        doThrow(new ScheduleSyncInProgressException("Already running"))
                .when(scheduleService).syncSchedule(null);
        assertThatCode(job::syncSchedulePeriodically).doesNotThrowAnyException();

        doThrow(new IllegalStateException("Network error"))
                .when(scheduleService).syncSchedule(null);
        assertThatCode(job::syncSchedulePeriodically).doesNotThrowAnyException();
    }
}
