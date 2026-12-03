CREATE TABLE student_account (
    id UUID PRIMARY KEY,
    username VARCHAR(32) NOT NULL UNIQUE,
    email VARCHAR(254) NOT NULL UNIQUE,
    full_name VARCHAR(120) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL DEFAULT 'STUDENT',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT student_account_role_check CHECK (role = 'STUDENT'),
    CONSTRAINT student_account_username_check CHECK (username ~ '^[a-z0-9_-]{3,32}$'),
    CONSTRAINT student_account_reserved_username_check CHECK (username NOT IN ('manager', 'recruiter')),
    CONSTRAINT student_account_email_normalized CHECK (email = lower(email))
);

ALTER TABLE job_application ADD COLUMN student_id UUID REFERENCES student_account(id);
CREATE INDEX job_application_student_id_idx ON job_application(student_id);
