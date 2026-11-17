-- Initial schema, per the class diagram: docs/diagrams/01_классы.md (prompt 01).
-- Compositions are mapped to FKs with ON DELETE CASCADE; authorship FKs keep history intact.

CREATE TABLE users (
    id            uuid PRIMARY KEY,
    email         varchar(255) NOT NULL,
    nickname      varchar(255) NOT NULL,
    password_hash varchar(255) NOT NULL,
    created_at    timestamp    NOT NULL DEFAULT now(),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT uq_users_nickname UNIQUE (nickname)
);

CREATE TABLE project (
    id          uuid PRIMARY KEY,
    title       varchar(255) NOT NULL,
    description text,
    created_at  timestamp    NOT NULL DEFAULT now()
);

CREATE TABLE project_member (
    id         uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    user_id    uuid NOT NULL,
    CONSTRAINT fk_project_member_project FOREIGN KEY (project_id) REFERENCES project (id) ON DELETE CASCADE,
    CONSTRAINT fk_project_member_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uq_project_member_project_user UNIQUE (project_id, user_id)
);

CREATE TABLE project_member_roles (
    project_member_id uuid        NOT NULL,
    role              varchar(20) NOT NULL,
    CONSTRAINT pk_project_member_roles PRIMARY KEY (project_member_id, role),
    CONSTRAINT fk_pm_roles_member FOREIGN KEY (project_member_id) REFERENCES project_member (id) ON DELETE CASCADE
);

CREATE TABLE ticket (
    id          uuid PRIMARY KEY,
    project_id  uuid NOT NULL,
    author_id   uuid NOT NULL,
    assigned_id uuid,
    title       varchar(255) NOT NULL,
    description text         NOT NULL,
    deadline    timestamp,
    status      varchar(20)  NOT NULL,
    priority    varchar(10)  NOT NULL,
    created_at  timestamp    NOT NULL DEFAULT now(),
    closed_at   timestamp,
    CONSTRAINT fk_ticket_project FOREIGN KEY (project_id) REFERENCES project (id) ON DELETE CASCADE,
    CONSTRAINT fk_ticket_author FOREIGN KEY (author_id) REFERENCES project_member (id),
    CONSTRAINT fk_ticket_assigned FOREIGN KEY (assigned_id) REFERENCES project_member (id) ON DELETE SET NULL
);

CREATE TABLE attachment (
    id          uuid PRIMARY KEY,
    ticket_id   uuid NOT NULL,
    uploaded_by uuid NOT NULL,
    file_url    text NOT NULL,
    file_name   varchar(255) NOT NULL,
    file_size   bigint NOT NULL,
    created_at  timestamp NOT NULL DEFAULT now(),
    CONSTRAINT fk_attachment_ticket FOREIGN KEY (ticket_id) REFERENCES ticket (id) ON DELETE CASCADE
);

CREATE TABLE fix_record (
    id             uuid PRIMARY KEY,
    ticket_id      uuid NOT NULL,
    author_id      uuid NOT NULL,
    tester_id      uuid,
    release        varchar(255) NOT NULL,
    verdict        varchar(10)  NOT NULL,
    tester_comment text,
    created_at     timestamp    NOT NULL DEFAULT now(),
    reviewed_at    timestamp,
    CONSTRAINT fk_fix_record_ticket FOREIGN KEY (ticket_id) REFERENCES ticket (id) ON DELETE CASCADE,
    CONSTRAINT fk_fix_record_author FOREIGN KEY (author_id) REFERENCES project_member (id),
    CONSTRAINT fk_fix_record_tester FOREIGN KEY (tester_id) REFERENCES project_member (id)
);

CREATE TABLE fix_record_commit_links (
    fix_record_id uuid NOT NULL,
    commit_link   text    NOT NULL,
    sort_order    integer NOT NULL,
    CONSTRAINT pk_fix_record_commit_links PRIMARY KEY (fix_record_id, sort_order),
    CONSTRAINT fk_commit_links_record FOREIGN KEY (fix_record_id) REFERENCES fix_record (id) ON DELETE CASCADE
);

-- Indexes on FK columns (PostgreSQL does not create them automatically).
CREATE INDEX idx_project_member_project ON project_member (project_id);
CREATE INDEX idx_project_member_user ON project_member (user_id);
CREATE INDEX idx_ticket_project ON ticket (project_id);
CREATE INDEX idx_ticket_author ON ticket (author_id);
CREATE INDEX idx_ticket_assigned ON ticket (assigned_id);
CREATE INDEX idx_attachment_ticket ON attachment (ticket_id);
CREATE INDEX idx_fix_record_ticket ON fix_record (ticket_id);
