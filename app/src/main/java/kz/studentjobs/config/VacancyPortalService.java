package kz.studentjobs.config;

import kz.studentjobs.domain.ApplicationId;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@Service
public class VacancyPortalService {
    private final JdbcTemplate jdbc;
    private final ApplicationService applications;
    @PersistenceContext private EntityManager entityManager;

    public VacancyPortalService(JdbcTemplate jdbc, ApplicationService applications) {
        this.jdbc = jdbc;
        this.applications = applications;
    }

    public record Vacancy(UUID id, String title, String company, String location,
                          String salary, String description, boolean active) {}
    public record ApplicationRow(UUID id, String businessKey, String title, String status,
                                 String studentName, String email, String company, String location,
                                 String university, Integer studyYear, String phone, String motivation) {}
    public record ApplicationCreated(UUID id, String status) {}

    private static final RowMapper<Vacancy> VACANCY = (rs, n) -> new Vacancy(
            rs.getObject("id", UUID.class), rs.getString("title"), rs.getString("company"),
            rs.getString("location"), rs.getString("salary"), rs.getString("description"),
            rs.getBoolean("active"));
    private static final RowMapper<ApplicationRow> APPLICATION = (rs, n) -> new ApplicationRow(
            rs.getObject("id", UUID.class), rs.getString("business_key"), rs.getString("title"),
            rs.getString("status"), rs.getString("full_name"), rs.getString("email"),
            rs.getString("company"), rs.getString("location"), rs.getString("university"),
            rs.getObject("study_year", Integer.class), rs.getString("phone"), rs.getString("motivation"));
    private static final String APPLICATION_QUERY = """
            SELECT a.id, a.business_key, a.title, a.status, s.full_name, s.email,
                   v.company, v.location, q.university, q.study_year, q.phone, q.motivation
            FROM job_application a
            LEFT JOIN student_account s ON s.id = a.student_id
            LEFT JOIN vacancy_questionnaire q ON q.application_id = a.id
            LEFT JOIN vacancy v ON v.id = q.vacancy_id
            """;

    @Transactional(readOnly = true)
    public List<Vacancy> catalog() {
        return jdbc.query("SELECT * FROM vacancy WHERE active = true ORDER BY created_at DESC", VACANCY);
    }

    @Transactional(readOnly = true)
    public List<Vacancy> ownedVacancies(String actor) {
        return jdbc.query("SELECT * FROM vacancy WHERE created_by = ? ORDER BY created_at DESC", VACANCY, actor);
    }

    @Transactional
    public Vacancy createVacancy(String actor, String title, String company, String location,
                                 String salary, String description) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO vacancy (id,title,company,location,salary,description,created_by) VALUES (?,?,?,?,?,?,?)",
                id, title.strip(), company.strip(), location.strip(), salary.strip(), description.strip(), actor);
        return jdbc.queryForObject("SELECT * FROM vacancy WHERE id = ?", VACANCY, id);
    }

    @Transactional
    public void closeVacancy(UUID id, String actor) {
        if (jdbc.update("UPDATE vacancy SET active = false WHERE id = ? AND created_by = ?", id, actor) == 0)
            throw new PortalNotFound();
    }

    @Transactional
    public ApplicationCreated apply(UUID vacancyId, String actor, String university, int year,
                                    String phone, String motivation) {
        // Serialize vacancy closure with application creation.
        Vacancy vacancy = jdbc.query("SELECT * FROM vacancy WHERE id = ? AND active = true FOR UPDATE",
                VACANCY, vacancyId).stream().findFirst().orElseThrow(PortalNotFound::new);
        UUID studentId = jdbc.query("SELECT id FROM student_account WHERE username = ?",
                (rs, n) -> rs.getObject("id", UUID.class), StudentAccountService.normalizeUsername(actor))
                .stream().findFirst().orElseThrow(PortalNotFound::new);
        // Existing UNIQUE business_key rejects repeat applications for the same vacancy and student.
        String key = "APP-VAC-" + UUID.nameUUIDFromBytes((studentId + ":" + vacancyId)
                .getBytes(StandardCharsets.UTF_8));
        var created = applications.registerForStudent(ApplicationId.newId(), key, vacancy.title(), actor);
        entityManager.flush();
        jdbc.update("INSERT INTO vacancy_questionnaire (application_id,vacancy_id,university,study_year,phone,motivation) VALUES (?,?,?,?,?,?)",
                created.id(), vacancyId, university.strip(), year, phone.strip(), motivation.strip());
        return new ApplicationCreated(created.id(), "DRAFT");
    }

    @Transactional(readOnly = true)
    public List<ApplicationRow> mine(String actor) {
        return jdbc.query(APPLICATION_QUERY + " WHERE s.username = ? ORDER BY a.created_at DESC",
                APPLICATION, StudentAccountService.normalizeUsername(actor));
    }

    @Transactional(readOnly = true)
    public List<ApplicationRow> allApplications() {
        return jdbc.query(APPLICATION_QUERY + " ORDER BY a.created_at DESC", APPLICATION);
    }

    public static class PortalNotFound extends RuntimeException {}
}
