package kz.studentjobs.config;

import kz.studentjobs.domain.DuplicateStudentAccount;
import kz.studentjobs.persistence.StudentAccountEntity;
import kz.studentjobs.persistence.StudentAccountJpa;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
public class StudentAccountService {

    private final StudentAccountJpa accounts;
    private final PasswordEncoder passwordEncoder;

    public StudentAccountService(StudentAccountJpa accounts, PasswordEncoder passwordEncoder) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public StudentDetails register(String username, String email, String fullName, String password) {
        String normalized = normalizeUsername(username);

        // Dev staff identities are reserved in every profile.
        if (normalized.equals("manager") || normalized.equals("recruiter")) {
            throw new DuplicateStudentAccount();
        }

        StudentAccountEntity account = new StudentAccountEntity(
                UUID.randomUUID(),
                normalized,
                email.trim().toLowerCase(Locale.ROOT),
                fullName.strip(),
                passwordEncoder.encode(password)
        );

        try {
            accounts.insert(account);
        } catch (DataIntegrityViolationException ex) {
            // The database UNIQUE constraints also protect concurrent registrations.
            throw new DuplicateStudentAccount();
        }

        return new StudentDetails(account.getId(), account.getUsername(),
                account.getEmail(), account.getFullName(), account.getRole());
    }

    @Transactional(readOnly = true)
    public UserDetails loadUser(String username) {
        StudentAccountEntity account = accounts.findByUsername(normalizeUsername(username))
                .orElseThrow(() -> new UsernameNotFoundException("Account not found"));

        return User.withUsername(account.getUsername())
                .password(account.getPasswordHash())
                .roles(account.getRole())
                .build();
    }

    public static String normalizeUsername(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }
}
