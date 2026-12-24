-- Leave types (fixed seeded list)
CREATE TABLE leave_types (
                             code VARCHAR(20) PRIMARY KEY,
                             name VARCHAR(60) NOT NULL,
                             default_annual_days INT NOT NULL,
                             paid BOOLEAN NOT NULL DEFAULT TRUE
);

INSERT INTO leave_types (code, name, default_annual_days, paid) VALUES
                                                                    ('CASUAL', 'Casual Leave', 12, TRUE),
                                                                    ('SICK',   'Sick Leave', 12, TRUE),
                                                                    ('EARNED', 'Earned Leave', 15, TRUE),
                                                                    ('UNPAID', 'Unpaid Leave', 0, FALSE);

-- Per-employee, per-year balance
CREATE TABLE leave_balances (
                                id UUID PRIMARY KEY,
                                organization_id UUID NOT NULL,
                                employee_id UUID NOT NULL,
                                emp_id VARCHAR(64) NOT NULL,
                                year INT NOT NULL,
                                leave_type VARCHAR(20) NOT NULL REFERENCES leave_types(code),
                                allocated INT NOT NULL,
                                used INT NOT NULL DEFAULT 0,
                                CONSTRAINT uq_leave_balance UNIQUE (employee_id, year, leave_type)
);

CREATE INDEX idx_leave_balance_org_year ON leave_balances (organization_id, year);

-- Leave requests
CREATE TABLE leave_requests (
                                id UUID PRIMARY KEY,
                                organization_id UUID NOT NULL,
                                employee_id UUID NOT NULL,
                                emp_id VARCHAR(64) NOT NULL,
                                leave_type VARCHAR(20) NOT NULL REFERENCES leave_types(code),
                                from_date DATE NOT NULL,
                                to_date DATE NOT NULL,
                                days INT NOT NULL,
                                reason TEXT NOT NULL,
                                status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
                                admin_note TEXT,
                                reviewed_by UUID,
                                reviewed_on BIGINT,
                                created_on BIGINT NOT NULL,
                                updated_on BIGINT
);

CREATE INDEX idx_leave_req_org_status ON leave_requests (organization_id, status, created_on DESC);
CREATE INDEX idx_leave_req_emp_dates ON leave_requests (emp_id, from_date, to_date);