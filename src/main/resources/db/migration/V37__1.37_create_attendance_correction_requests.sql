CREATE TABLE attendance_correction_requests (
                                                id               UUID PRIMARY KEY,
                                                organization_id  UUID         NOT NULL,
                                                employee_id      UUID         NOT NULL,
                                                emp_id           VARCHAR(64)  NOT NULL,
                                                attendance_uuid  UUID,
                                                attendance_date  DATE         NOT NULL,
                                                current_status   VARCHAR(20)  NOT NULL,
                                                requested_status VARCHAR(20)  NOT NULL,
                                                reason           TEXT         NOT NULL,
                                                proof_object_key VARCHAR(512),
                                                status           VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
                                                admin_note       TEXT,
                                                reviewed_by      UUID,
                                                reviewed_on      BIGINT,
                                                created_on       BIGINT       NOT NULL,
                                                updated_on       BIGINT
);

-- One open request per employee per date (prevents duplicate pending requests)
CREATE UNIQUE INDEX uq_corr_emp_date_pending
    ON attendance_correction_requests (emp_id, attendance_date)
    WHERE status = 'PENDING';

CREATE INDEX idx_corr_org_status
    ON attendance_correction_requests (organization_id, status, created_on DESC);

CREATE INDEX idx_corr_emp
    ON attendance_correction_requests (emp_id, created_on DESC);