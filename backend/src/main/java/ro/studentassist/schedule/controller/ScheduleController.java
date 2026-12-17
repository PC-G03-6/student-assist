package ro.studentassist.schedule.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ro.studentassist.auth.AuthContext;
import ro.studentassist.auth.AuthenticatedUser;
import ro.studentassist.schedule.dto.GroupDto;
import ro.studentassist.schedule.dto.PersonalScheduleResponseDto;
import ro.studentassist.schedule.dto.SavePersonalScheduleRequest;
import ro.studentassist.schedule.dto.ScheduleResponseDto;
import ro.studentassist.schedule.dto.ScheduleValidationResponse;
import ro.studentassist.schedule.dto.SpecializationDto;
import ro.studentassist.schedule.dto.ValidateScheduleRequest;
import ro.studentassist.schedule.scraper.ScraperSyncResult;
import ro.studentassist.schedule.service.ScheduleService;

import java.util.List;

/**
 * Controller REST pentru expunerea specializărilor, grupelor, orarului UBB FMI,
 * validarea suprapunerilor, salvarea orarului personal și sincronizarea periodică.
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ScheduleController {

    private final ScheduleService scheduleService;
    private final AuthContext authContext;

    /**
     * Listează specializările disponibile din orarul UBB FMI.
     */
    @GetMapping("/specializations")
    public List<SpecializationDto> getSpecializations(
            @RequestParam(required = false) String degree,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String language
    ) {
        return scheduleService.getSpecializations(degree, year, language);
    }

    /**
     * Listează grupele academice disponibile, filtrate opțional după specializare, an și ciclu.
     */
    @GetMapping("/groups")
    public List<GroupDto> getGroups(
            @RequestParam(required = false) String specialization,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String degree
    ) {
        return scheduleService.getGroups(specialization, year, degree);
    }

    /**
     * Returnează orarul grupei cerute, cu filtrare opțională după subgrupă, frecvență, zi și tip.
     */
    @GetMapping("/schedule")
    public ScheduleResponseDto getSchedule(
            @RequestParam String group,
            @RequestParam(required = false) String subgroup,
            @RequestParam(required = false) String frequency,
            @RequestParam(required = false) String day,
            @RequestParam(required = false) String type
    ) {
        return scheduleService.getScheduleForGroup(group, subgroup, frequency, day, type);
    }

    /**
     * Declanșează sincronizarea orarului UBB FMI din sursa oficială în baza de date SQLite.
     */
    @PostMapping("/schedule/sync")
    public ScraperSyncResult syncSchedule(
            @RequestParam(required = false) List<String> specializations
    ) {
        return scheduleService.syncSchedule(specializations);
    }

    /**
     * Verifică dacă o selecție de ore (oficiale + custom) conține suprapuneri.
     */
    @PostMapping("/schedule/validate")
    public ScheduleValidationResponse validateSchedule(
            @Valid @RequestBody ValidateScheduleRequest request
    ) {
        return scheduleService.validateSchedule(request);
    }

    /**
     * Returnează orarul personalizat al studentului autentificat.
     */
    @GetMapping("/schedule/my")
    public PersonalScheduleResponseDto getMySchedule(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        AuthenticatedUser user = authContext.requireUser(authorization);
        return scheduleService.getPersonalSchedule(user.userId());
    }

    /**
     * Salvează selecția personală de orar a studentului autentificat (respinge suprapunerile cu 409).
     */
    @PutMapping("/schedule/my")
    public PersonalScheduleResponseDto saveMySchedule(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody SavePersonalScheduleRequest request
    ) {
        AuthenticatedUser user = authContext.requireUser(authorization);
        return scheduleService.savePersonalSchedule(user.userId(), request);
    }

    /**
     * Resetează configurația personală de orar a studentului autentificat.
     */
    @DeleteMapping("/schedule/my")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMySchedule(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        AuthenticatedUser user = authContext.requireUser(authorization);
        scheduleService.deletePersonalSchedule(user.userId());
    }
}
