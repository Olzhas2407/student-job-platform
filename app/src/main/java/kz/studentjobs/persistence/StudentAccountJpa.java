package kz.studentjobs.persistence;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class StudentAccountJpa {

    private final EntityManager em;

    public StudentAccountJpa(EntityManager em) {
        this.em = em;
    }

    public Optional<StudentAccountEntity> findByUsername(String username) {
        return em.createQuery("""
                select s from StudentAccountEntity s
                where s.username = :username
                """, StudentAccountEntity.class)
                .setParameter("username", username)
                .getResultList()
                .stream()
                .findFirst();
    }

    public void insert(StudentAccountEntity account) {
        em.persist(account);
        em.flush();
    }
}
