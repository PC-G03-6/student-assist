package ro.studentassist.schedule.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Proprietăți configurabile pentru scraper-ul orarului UBB FMI.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "studentassist.schedule")
public class ScheduleProperties {

    /**
     * URL-ul de bază unde sunt publicate orarele UBB FMI.
     */
    private String baseUrl = "https://www.cs.ubbcluj.ro/files/orar";

    /**
     * Configurația semestrială explicită (ex: "2026-1"). Dacă este goală, se detectează automat.
     */
    private String configurationId = "";

    /**
     * Timeout în milisecunde pentru cererile HTTP către site-ul UBB.
     */
    private int timeoutMs = 15000;

    /**
     * Întârziere între cererile consecutive pentru a evita supraîncărcarea serverului UBB.
     */
    private long requestDelayMs = 100;

    /**
     * Activează încărcarea automată a seed-ului JSON la pornire dacă baza de date este goală.
     */
    private boolean seedEnabled = true;

    /**
     * Calea resursei JSON folosite pentru popularea inițială a orarului.
     */
    private String seedResource = "seed/schedule-seed.json";

    /**
     * Activează jobul periodic de sincronizare a orarului UBB FMI.
     */
    private boolean syncEnabled = true;

    /**
     * Expresia cron pentru sincronizarea periodică a orarului.
     */
    private String syncCron = "0 0 3 * * *";

    /**
     * Fusul orar pentru rularea jobului cron de sincronizare.
     */
    private String syncZone = "Europe/Bucharest";

    /**
     * Declanșează sincronizarea asincronă la pornirea aplicației dacă este activată.
     */
    private boolean syncOnStartup = false;
}
