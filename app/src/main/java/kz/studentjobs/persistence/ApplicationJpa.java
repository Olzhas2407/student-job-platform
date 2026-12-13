package kz.studentjobs.persistence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

@Repository
public class ApplicationJpa {

    private final EntityManager em;

    public ApplicationJpa(EntityManager em) {
        this.em = em;
    }

    public void insert(ApplicationEntity application) {
        em.persist(application);
    }

    public Optional<ApplicationEntity> findById(UUID id) {
        return Optional.ofNullable(
                em.find(ApplicationEntity.class, id)
        );
    }

    public Optional<ApplicationEntity> findByIdForUpdate(UUID id) {
        return Optional.ofNullable(em.find(ApplicationEntity.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    public List<ApplicationEntity> findByStudentId(UUID studentId) {
        return em.createQuery("""
                select a from ApplicationEntity a
                where a.studentId = :studentId
                order by a.createdAt desc
                """, ApplicationEntity.class)
                .setParameter("studentId", studentId)
                .getResultList();
    }

    public int count(String businessKey) {
        Long result = em.createQuery(
                        """
                        select count(a)
                        from ApplicationEntity a
                        where a.businessKey = :businessKey
                        """,
                        Long.class
                )
                .setParameter("businessKey", businessKey)
                .getSingleResult();

        return result.intValue();
    }

    public void flush() {
        em.flush();
    }
}