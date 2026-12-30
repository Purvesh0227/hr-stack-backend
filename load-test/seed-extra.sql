-- Run again right before the attendance test: the OTP 123456 lasts 1 hour.
CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO otp (uuid, otp, created_by, created_on, expires_on, otp_date, department, organization_id)
SELECT gen_random_uuid(), crypt('123456', gen_salt('bf', 10)), u.id,
       (extract(epoch FROM now()) * 1000)::bigint,
    (extract(epoch FROM now() + interval '1 hour') * 1000)::bigint,
    (extract(epoch FROM date_trunc('day', now())) * 1000)::bigint,
    'IT', u.organization_id
FROM users u WHERE u.email = 'admin@load.test';

INSERT INTO salary_structure (emp_id, basic, hra, allowances, pf_applicable, organization_id)
SELECT u.emp_id, 30000, 12000, 8000, true, u.organization_id
FROM users u WHERE u.role = 'EMPLOYEE' AND u.email LIKE '%@load.test'
    ON CONFLICT DO NOTHING;