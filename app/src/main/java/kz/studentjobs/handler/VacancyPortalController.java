package kz.studentjobs.handler;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import kz.studentjobs.config.VacancyPortalService;
import kz.studentjobs.config.VacancyPortalService.*;
import kz.studentjobs.domain.DuplicateApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.http.converter.HttpMessageNotReadableException;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/portal")
public class VacancyPortalController {
    private final VacancyPortalService service;

    public VacancyPortalController(VacancyPortalService service) { this.service = service; }

    public record VacancyRequest(@NotBlank @Size(max=120) String title,
                                 @NotBlank @Size(max=120) String company,
                                 @NotBlank @Size(max=120) String location,
                                 @NotBlank @Size(max=80) String salary,
                                 @NotBlank @Size(max=2000) String description) {}
    public record Questionnaire(@NotBlank @Size(max=150) String university,
                                @Min(1) @Max(7) int studyYear,
                                @NotBlank @Size(max=40) String phone,
                                @NotBlank @Size(max=1500) String motivation) {}

    @GetMapping("/vacancies")
    @PreAuthorize("hasAnyRole('STUDENT','RECRUITER','MANAGER')")
    public List<Vacancy> catalog() { return service.catalog(); }

    @GetMapping("/my-vacancies")
    @PreAuthorize("hasRole('RECRUITER')")
    public List<Vacancy> owned(Authentication auth) { return service.ownedVacancies(auth.getName()); }

    @PostMapping("/vacancies")
    @PreAuthorize("hasRole('RECRUITER')")
    @ResponseStatus(HttpStatus.CREATED)
    public Vacancy create(@Valid @RequestBody VacancyRequest body, Authentication auth) {
        return service.createVacancy(auth.getName(), body.title(), body.company(), body.location(), body.salary(), body.description());
    }

    @PostMapping("/vacancies/{id}/close")
    @PreAuthorize("hasRole('RECRUITER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void close(@PathVariable UUID id, Authentication auth) { service.closeVacancy(id, auth.getName()); }

    @PostMapping("/vacancies/{id}/apply")
    @PreAuthorize("hasRole('STUDENT')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationCreated apply(@PathVariable UUID id, @Valid @RequestBody Questionnaire body, Authentication auth) {
        return service.apply(id, auth.getName(), body.university(), body.studyYear(), body.phone(), body.motivation());
    }

    @GetMapping("/my-applications")
    @PreAuthorize("hasRole('STUDENT')")
    public List<ApplicationRow> mine(Authentication auth) { return service.mine(auth.getName()); }

    @GetMapping("/applications")
    @PreAuthorize("hasRole('MANAGER')")
    public List<ApplicationRow> all() { return service.allApplications(); }

    @ExceptionHandler(PortalNotFound.class)
    public ResponseEntity<Map<String,String>> missing() { return error(HttpStatus.NOT_FOUND, "NOT_FOUND", "Resource not found or vacancy closed"); }

    @ExceptionHandler(DuplicateApplication.class)
    public ResponseEntity<Map<String,String>> duplicate() { return error(HttpStatus.CONFLICT, "CONFLICT", "You have already applied to this vacancy"); }

    @ExceptionHandler({MethodArgumentNotValidException.class, MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<Map<String,String>> invalid() { return error(HttpStatus.BAD_REQUEST, "VALIDATION", "Check the form fields"); }

    private ResponseEntity<Map<String,String>> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(Map.of("code", code, "message", message,
                "correlationId", CorrelationFilter.correlation()));
    }
}
