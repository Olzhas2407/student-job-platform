package kz.studentjobs.domain;

public class DuplicateStudentAccount extends RuntimeException {
    public DuplicateStudentAccount() {
        super("Username or email is already registered");
    }
}
