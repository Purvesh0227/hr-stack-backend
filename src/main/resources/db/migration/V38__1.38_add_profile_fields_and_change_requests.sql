-- Add new profile fields to users
ALTER TABLE users
    ADD COLUMN address TEXT,
    ADD COLUMN emergency_contact_name VARCHAR(120),
    ADD COLUMN emergency_contact_phone VARCHAR(15),
    ADD COLUMN pan_number VARCHAR(10),
    ADD COLUMN bank_account_number VARCHAR(30),
    ADD COLUMN bank_ifsc_code VARCHAR(11),
    ADD COLUMN bank_name VARCHAR(100);

-- Create table for sensitive field change requests
CREATE TABLE profile_change_requests (
                                         id UUID PRIMARY KEY,
                                         organization_id UUID NOT NULL,
                                         employee_id UUID NOT NULL,
                                         emp_id VARCHAR(50) NOT NULL,
                                         field_name VARCHAR(50) NOT NULL,
                                         old_value TEXT,
                                         new_value TEXT NOT NULL,
                                         status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
                                         admin_note TEXT,
                                         reviewed_by UUID,
                                         reviewed_on BIGINT,
                                         created_on BIGINT NOT NULL,
                                         updated_on BIGINT
);
CREATE INDEX idx_profile_changes_org_status ON profile_change_requests (organization_id, status);