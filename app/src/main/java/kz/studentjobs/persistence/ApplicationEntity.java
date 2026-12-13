package kz.studentjobs.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "job_application")
public class ApplicationEntity {

    @Id
    private UUID id;

    @Column(name = "business_key", nullable = false, unique = true)
    private String businessKey;

    @Column(nullable = false)
    private String status;

    @Column(nullable = false)
    private String title;

    @Column(name = "student_id")
    private UUID studentId;

    @Column(
            name = "created_at",
            insertable = false,
            updatable = false
    )
    private OffsetDateTime createdAt;

    protected ApplicationEntity() {
    }

    public ApplicationEntity(
            UUID id,
            String businessKey,
            String status,
            String title
    ) {
        this(id, businessKey, status, title, null);
    }

    public ApplicationEntity(UUID id, String businessKey, String status,
                             String title, UUID studentId) {
        this.id = id;
        this.studentId = studentId;
        this.businessKey = businessKey;
        this.status = status;
        this.title = title;
    }

    public UUID getStudentId() {
        return studentId;
    }

    public UUID getId() {
        return id;
    }

    public String getBusinessKey() {
        return businessKey;
    }

    public String getStatus() {
        return status;
    }

    public String getTitle() {
        return title;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
    public void changeStatus(String status) {
        this.status = status;
    }
}