CREATE TABLE vacancy (
    id UUID PRIMARY KEY,
    title VARCHAR(120) NOT NULL,
    company VARCHAR(120) NOT NULL,
    location VARCHAR(120) NOT NULL,
    salary VARCHAR(80) NOT NULL,
    description VARCHAR(2000) NOT NULL,
    created_by VARCHAR(32) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE vacancy_questionnaire (
    application_id UUID PRIMARY KEY REFERENCES job_application(id) ON DELETE CASCADE,
    vacancy_id UUID NOT NULL REFERENCES vacancy(id),
    university VARCHAR(150) NOT NULL,
    study_year INTEGER NOT NULL CHECK (study_year BETWEEN 1 AND 7),
    phone VARCHAR(40) NOT NULL,
    motivation VARCHAR(1500) NOT NULL
);
CREATE INDEX vacancy_questionnaire_vacancy_idx ON vacancy_questionnaire(vacancy_id);
