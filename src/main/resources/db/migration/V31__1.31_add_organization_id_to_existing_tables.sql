
-- users: ADMIN/EMPLOYEE require org; SYSTEM_ADMIN may have none.
ALTER TABLE users
    ADD COLUMN organization_id UUID
        REFERENCES organization (id);

ALTER TABLE users
    ADD CONSTRAINT ck_users_org_required
        CHECK (UPPER(COALESCE(role, '')) = 'SYSTEM_ADMIN'
            OR organization_id IS NOT NULL);

CREATE INDEX idx_users_organization_id ON users (organization_id);

-- attendance
ALTER TABLE attendance
    ADD COLUMN organization_id UUID NOT NULL
        REFERENCES organization (id);

CREATE INDEX idx_attendance_org_marked_on
    ON attendance (organization_id, marked_on);

-- otp
ALTER TABLE otp
    ADD COLUMN organization_id UUID NOT NULL
        REFERENCES organization (id);

CREATE INDEX idx_otp_organization_id ON otp (organization_id);

-- qr_attendance_session
ALTER TABLE qr_attendance_session
    ADD COLUMN organization_id UUID NOT NULL
        REFERENCES organization (id);

CREATE INDEX idx_qr_session_organization_id
    ON qr_attendance_session (organization_id);

-- salary_structure
ALTER TABLE salary_structure
    ADD COLUMN organization_id UUID NOT NULL
        REFERENCES organization (id);

CREATE INDEX idx_salary_structure_organization_id
    ON salary_structure (organization_id);

-- salary_slip
ALTER TABLE salary_slip
    ADD COLUMN organization_id UUID NOT NULL
        REFERENCES organization (id);

CREATE INDEX idx_salary_slip_org_year_month
    ON salary_slip (organization_id, year, month);

-- announcement
ALTER TABLE announcement
    ADD COLUMN organization_id UUID NOT NULL
        REFERENCES organization (id);

CREATE INDEX idx_announcement_organization_id
    ON announcement (organization_id);

-- support_ticket
ALTER TABLE support_ticket
    ADD COLUMN organization_id UUID NOT NULL
        REFERENCES organization (id);

CREATE INDEX idx_support_ticket_organization_id
    ON support_ticket (organization_id);

