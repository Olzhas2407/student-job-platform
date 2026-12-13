package kz.studentjobs.config;

import kz.studentjobs.domain.ApplicationId;
import kz.studentjobs.domain.ApplicationEligibilityPort;
import kz.studentjobs.domain.ApplicationNotFound;
import kz.studentjobs.domain.ApplicationNotificationPort;
import kz.studentjobs.domain.ApplicationRule;
import kz.studentjobs.domain.ApplicationStatus;
import kz.studentjobs.domain.DuplicateApplication;
import kz.studentjobs.persistence.ApplicationEntity;
import kz.studentjobs.persistence.ApplicationJpa;
import kz.studentjobs.persistence.StudentAccountJpa;
import kz.studentjobs.persistence.StudentAccountEntity;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.UUID;

@Service
public class ApplicationService {
    private static final Logger log =
            LoggerFactory.getLogger(ApplicationService.class);
    private final ApplicationRule rules;
    private final ApplicationJpa applications;
    private final ApplicationNotificationPort notifications;
    private final StudentAccountJpa students;
    private final ApplicationEligibilityPort eligibility;

    public ApplicationService(
            ApplicationRule rules,
            ApplicationJpa applications,
            ApplicationNotificationPort notifications,
            StudentAccountJpa students,
            ApplicationEligibilityPort eligibility
    ) {
        this.rules = rules;
        this.applications = applications;
        this.notifications = notifications;
        this.students = students;
        this.eligibility = eligibility;
    }

    public ApplicationStatus move(
            ApplicationStatus from,
            ApplicationStatus to
    ) {
        rules.check(from, to);
        return to;
    }

    @Transactional
    public ApplicationDetails register(
            ApplicationId id,
            String businessKey,
            String title
    ) {
        return create(id, businessKey, title, null);
    }

    @Transactional
    public ApplicationDetails registerForStudent(ApplicationId id, String businessKey,
                                                  String title, String username) {
        return create(id, businessKey, title, studentId(username));
    }

    private ApplicationDetails create(ApplicationId id, String businessKey, String title, UUID studentId) {
        try {
            ApplicationEntity entity =
                    new ApplicationEntity(
                            id.asUuid(),
                            businessKey,
                            ApplicationStatus.DRAFT.name(),
                            title,
                            studentId
                    );

            applications.insert(entity);
            applications.flush();

            notifications.applicationRegistered(businessKey);

            return new ApplicationDetails(
                    entity.getId(),
                    entity.getBusinessKey(),
                    entity.getStatus(),
                    entity.getTitle()
            );

        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateApplication(businessKey);
        }
    }

    @Transactional(readOnly = true)
    public ApplicationDetails findById(UUID id) {
        // portal recruiter visibility: student applications are manager-only for staff.
        var portalAuth = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        if (portalAuth != null && portalAuth.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_RECRUITER"))) {
            return applications.findById(id)
                    .filter(application -> application.getStudentId() == null)
                    .map(ApplicationService::toDetails)
                    .orElseThrow(() -> new ApplicationNotFound(id));
        }


        ApplicationEntity entity = applications.findById(id)
                .orElseThrow(() -> new ApplicationNotFound(id));

        return new ApplicationDetails(
                entity.getId(),
                entity.getBusinessKey(),
                entity.getStatus(),
                entity.getTitle()
        );
    }

    @Transactional(readOnly = true)
    public ApplicationDetails findByIdForStudent(UUID id, String username) {
        UUID studentId = studentId(username);
        ApplicationEntity entity = applications.findById(id)
                .filter(application -> studentId.equals(application.getStudentId()))
                .orElseThrow(() -> new ApplicationNotFound(id));
        return toDetails(entity);
    }

    @Transactional(readOnly = true)
    public List<ApplicationDetails> findForStudent(String username) {
        return applications.findByStudentId(studentId(username))
                .stream().map(ApplicationService::toDetails).toList();
    }

    private UUID studentId(String username) {
        return students.findByUsername(StudentAccountService.normalizeUsername(username))
                .map(StudentAccountEntity::getId)
                .orElseThrow(() -> new UsernameNotFoundException("Account not found"));
    }

    private static ApplicationDetails toDetails(ApplicationEntity entity) {
        return new ApplicationDetails(entity.getId(), entity.getBusinessKey(),
                entity.getStatus(), entity.getTitle());
    }

    @Transactional
    public void insertTwice(String businessKey) {
        try {
            applications.insert(
                    new ApplicationEntity(
                            ApplicationId.newId().asUuid(),
                            businessKey,
                            ApplicationStatus.DRAFT.name(),
                            "First application"
                    )
            );

            applications.insert(
                    new ApplicationEntity(
                            ApplicationId.newId().asUuid(),
                            businessKey,
                            ApplicationStatus.DRAFT.name(),
                            "Second application"
                    )
            );

            applications.flush();

        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateApplication(businessKey);
        }
    }
    @PreAuthorize("hasRole('MANAGER')")
    @Transactional
    public ApplicationDetails submit(
            UUID id,
            String actor
    ) {

        ApplicationEntity entity =
                applications.findByIdForUpdate(id)
                        .orElseThrow(
                                () -> new ApplicationNotFound(id)
                        );

        ApplicationStatus from =
                ApplicationStatus.valueOf(
                        entity.getStatus()
                );

        ApplicationStatus to =
                ApplicationStatus.SUBMITTED;

        // A successful repeated submit must not send a second HR request.
        // The row lock also serializes concurrent submissions for the same id.
        if (from == to) {
            return toDetails(entity);
        }
        rules.check(from, to);
        eligibility.checkBeforeSubmit(entity.getBusinessKey());

        entity.changeStatus(
                to.name()
        );

        applications.flush();

        log.info(
                "Application {} submitted",
                id
        );

        return new ApplicationDetails(
                entity.getId(),
                entity.getBusinessKey(),
                entity.getStatus(),
                entity.getTitle()
        );
    }
    public int count(String businessKey) {
        return applications.count(businessKey);
    }
}