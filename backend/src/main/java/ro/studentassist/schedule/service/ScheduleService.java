package ro.studentassist.schedule.service;

import ro.studentassist.schedule.dto.GroupDto;
import ro.studentassist.schedule.dto.PersonalScheduleResponseDto;
import ro.studentassist.schedule.dto.SavePersonalScheduleRequest;
import ro.studentassist.schedule.dto.ScheduleResponseDto;
import ro.studentassist.schedule.dto.ScheduleValidationResponse;
import ro.studentassist.schedule.dto.SpecializationDto;
import ro.studentassist.schedule.dto.ValidateScheduleRequest;
import ro.studentassist.schedule.scraper.ScraperSyncResult;

import java.util.List;

/**
 * Interfața publică a modulului {@code schedule} pentru interogarea orarului,
 * validarea suprapunerilor, salvarea preferințelor studentului, declanșarea sincronizării
 * și încărcarea seed-ului offline.
 */
public interface ScheduleService {

    /**
     * Listează specializările disponibile din baza de date, filtrate opțional după ciclu, an și limbă.
     */
    List<SpecializationDto> getSpecializations(String degree, Integer year, String language);

    /**
     * Listează grupele academice disponibile, filtrate opțional după specializare, an și ciclu de studii.
     */
    List<GroupDto> getGroups(String specialization, Integer year, String degree);

    /**
     * Returnează orarul complet al unei grupe, filtrat opțional după subgrupă, frecvență, zi și tip activitate.
     */
    ScheduleResponseDto getScheduleForGroup(
            String groupId,
            String subgroup,
            String frequency,
            String day,
            String type
    );

    /**
     * Verifică dacă o selecție de ore (oficiale + custom) conține suprapuneri de interval/frecvență.
     */
    ScheduleValidationResponse validateSchedule(ValidateScheduleRequest request);

    /**
     * Returnează orarul personalizat salvat al unui student autentificat.
     */
    PersonalScheduleResponseDto getPersonalSchedule(String userId);

    /**
     * Salvează orarul personalizat al unui student autentificat după verificarea lipsei suprapunerilor.
     */
    PersonalScheduleResponseDto savePersonalSchedule(String userId, SavePersonalScheduleRequest request);

    /**
     * Șterge configurația personală de orar a studentului autentificat.
     */
    void deletePersonalSchedule(String userId);

    /**
     * Declanșează sincronizarea orarului UBB FMI în baza de date SQLite.
     */
    ScraperSyncResult syncSchedule(List<String> specializationIds);

    /**
     * Încarcă snapshot-ul JSON inițial în SQLite dacă tabelele de orar sunt goale.
     */
    boolean loadSeedData(String resourcePath);
}
