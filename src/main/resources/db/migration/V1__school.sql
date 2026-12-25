-- One row per person who can sign in.
CREATE TABLE users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username      TEXT        NOT NULL UNIQUE CHECK (username = lower(username)),
    password_hash TEXT        NOT NULL,
    name          TEXT        NOT NULL CHECK (length(name) BETWEEN 1 AND 100),
    phone         TEXT CHECK (phone ~ '^[6-9][0-9]{9}$'),
    role          TEXT        NOT NULL CHECK (role IN ('ADMIN', 'TEACHER', 'STUDENT', 'PARENT')),
    active        BOOLEAN     NOT NULL DEFAULT TRUE,
    must_change   BOOLEAN     NOT NULL DEFAULT TRUE,
    version       INTEGER     NOT NULL DEFAULT 0, -- goes up when the password or access changes, which ends old sessions
    wrong_tries   INTEGER     NOT NULL DEFAULT 0,
    locked_until  TIMESTAMPTZ
);
CREATE SEQUENCE username_numbers START 1001;
CREATE UNIQUE INDEX one_parent_per_phone ON users (phone) WHERE role = 'PARENT';

CREATE TABLE teachers (
    user_id   BIGINT PRIMARY KEY REFERENCES users,
    salary    INTEGER NOT NULL CHECK (salary > 0), -- rupees a month
    joined_on DATE    NOT NULL
);

CREATE TABLE classes (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       TEXT    NOT NULL UNIQUE,
    yearly_fee INTEGER NOT NULL CHECK (yearly_fee >= 0),
    teacher_id BIGINT UNIQUE REFERENCES teachers -- a teacher looks after one class at most
);

CREATE TABLE subjects (
    id   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name TEXT NOT NULL UNIQUE
);

CREATE TABLE class_subjects (
    class_id   BIGINT REFERENCES classes,
    subject_id BIGINT REFERENCES subjects,
    PRIMARY KEY (class_id, subject_id)
);

CREATE TABLE students (
    user_id   BIGINT PRIMARY KEY REFERENCES users,
    class_id  BIGINT NOT NULL REFERENCES classes,
    parent_id BIGINT NOT NULL REFERENCES users
);
CREATE INDEX ON students (class_id);
CREATE INDEX ON students (parent_id);

CREATE TABLE attendance (
    student_id BIGINT  REFERENCES students,
    day        DATE,
    present    BOOLEAN NOT NULL,
    PRIMARY KEY (student_id, day)
);

CREATE TABLE marks (
    student_id BIGINT  REFERENCES students,
    subject_id BIGINT  REFERENCES subjects,
    term       INTEGER CHECK (term BETWEEN 1 AND 3),
    score      INTEGER NOT NULL CHECK (score BETWEEN 0 AND 100),
    PRIMARY KEY (student_id, subject_id, term)
);

CREATE TABLE fee_payments (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    student_id  BIGINT  NOT NULL REFERENCES students,
    amount      INTEGER NOT NULL CHECK (amount > 0),
    paid_on     DATE    NOT NULL,
    request_key UUID    NOT NULL UNIQUE -- the same form sent twice is recorded once
);
CREATE INDEX ON fee_payments (student_id);

CREATE TABLE salary_payments (
    teacher_id BIGINT  REFERENCES teachers,
    month      DATE    CHECK (extract(day FROM month) = 1),
    amount     INTEGER NOT NULL CHECK (amount > 0),
    paid_on    DATE    NOT NULL,
    PRIMARY KEY (teacher_id, month) -- a month can only be paid once
);

CREATE TABLE notices (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title      TEXT        NOT NULL CHECK (length(title) BETWEEN 1 AND 120),
    body       TEXT        NOT NULL CHECK (length(body) BETWEEN 1 AND 2000),
    class_id   BIGINT REFERENCES classes, -- empty means the whole school
    author_id  BIGINT      NOT NULL REFERENCES users,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE feedback (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users,
    message    TEXT        NOT NULL CHECK (length(message) BETWEEN 1 AND 1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
