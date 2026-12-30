-- Test company, 1 admin, 100 employees, about 20 days of attendance.
CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO organization (id, name, org_code, status, source, last_emp_seq, created_on, updated_on)
VALUES ('11111111-1111-1111-1111-111111111111', 'Load Test Co', 'LOADCO', 'ACTIVE', 'SYSTEM_ADMIN_CREATED', 101,
        (extract(epoch FROM now()) * 1000)::bigint, (extract(epoch FROM now()) * 1000)::bigint);

INSERT INTO users (id, emp_id, first_name, last_name, email, mobile, password, role, status,
                   two_factor_enabled, organization_id, created_on, updated_on)
SELECT gen_random_uuid(), 'LOADCO_' || n, 'Test', 'User ' || n,
       CASE WHEN n = 0 THEN 'admin@load.test' ELSE 'emp' || n || '@load.test' END,
       (9000000000 + n)::text,
    crypt('Load@12345', gen_salt('bf', 10)),
       CASE WHEN n = 0 THEN 'ADMIN' ELSE 'EMPLOYEE' END,
       'ACTIVE', false, '11111111-1111-1111-1111-111111111111',
       (extract(epoch FROM now()) * 1000)::bigint, (extract(epoch FROM now()) * 1000)::bigint
FROM generate_series(0, 100) AS n;

INSERT INTO attendance (uuid, emp_id, marked_on, status, attendance_date, organization_id)
SELECT gen_random_uuid(), u.emp_id, (extract(epoch FROM d) * 1000)::bigint,
    CASE WHEN random() < 0.9 THEN 'PRESENT' ELSE 'ABSENT' END, d::date, u.organization_id
FROM users u
         CROSS JOIN generate_series(current_date - 27, current_date - 1, interval '1 day') AS d
WHERE u.role = 'EMPLOYEE' AND extract(isodow FROM d) < 6;