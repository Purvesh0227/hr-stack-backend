
-- 1) organization
CREATE TABLE organization (
                              id               UUID          NOT NULL PRIMARY KEY,
                              name             VARCHAR(200)  NOT NULL,
                              org_code         VARCHAR(20)   NOT NULL,                 -- uppercase alnum, employee-id prefix
                              status           VARCHAR(20)   NOT NULL DEFAULT 'PENDING_APPROVAL',
                              source           VARCHAR(30)   NOT NULL,
                              rejection_reason TEXT,
                              suspend_reason   TEXT,
                              approved_by      UUID,
                              approved_on      BIGINT,
                              created_by       UUID,                                   -- NULL when self-registered
                              last_emp_seq     INT           NOT NULL DEFAULT 0,       -- atomic employee-id counter
                              created_on       BIGINT        NOT NULL,
                              updated_on       BIGINT        NOT NULL,

                              CONSTRAINT uk_organization_org_code UNIQUE (org_code),
                              CONSTRAINT ck_organization_org_code CHECK (org_code ~ '^[A-Z0-9]{2,20}$'),
    CONSTRAINT ck_organization_status
        CHECK (status IN ('PENDING_APPROVAL', 'ACTIVE', 'SUSPENDED', 'REJECTED')),
    CONSTRAINT ck_organization_source
        CHECK (source IN ('SELF_REGISTERED', 'SYSTEM_ADMIN_CREATED')),
    CONSTRAINT ck_organization_last_emp_seq CHECK (last_emp_seq >= 0)
);

CREATE INDEX idx_organization_status ON organization (status);

-- 2) organization_document
CREATE TABLE organization_document (
                                       id              UUID          NOT NULL PRIMARY KEY,
                                       organization_id UUID          NOT NULL
                                           REFERENCES organization (id) ON DELETE CASCADE,
                                       doc_type        VARCHAR(20)   NOT NULL,
                                       doc_number      VARCHAR(50)   NOT NULL,
                                       object_key      VARCHAR(500)  NOT NULL,
                                       content_type    VARCHAR(100)  NOT NULL,
                                       size_bytes      BIGINT        NOT NULL,
                                       status          VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
                                       remark          TEXT,
                                       verified_by     UUID,
                                       verified_on     BIGINT,
                                       uploaded_on     BIGINT        NOT NULL,

                                       CONSTRAINT uk_org_document_type UNIQUE (organization_id, doc_type),
                                       CONSTRAINT ck_org_document_type CHECK (doc_type IN ('UDYAM', 'SHOP_ACT')),
                                       CONSTRAINT ck_org_document_status CHECK (status IN ('PENDING', 'VERIFIED', 'REJECTED')),
                                       CONSTRAINT ck_org_document_size CHECK (size_bytes > 0)
);

-- 3) invitation
CREATE TABLE invitation (
                            id               UUID          NOT NULL PRIMARY KEY,
                            organization_id  UUID          NOT NULL
                                REFERENCES organization (id) ON DELETE CASCADE,
                            email            VARCHAR(255)  NOT NULL,
                            role             VARCHAR(20)   NOT NULL,
                            token_hash       VARCHAR(64)   NOT NULL,
                            invited_by       UUID,
                            created_on       BIGINT        NOT NULL,
                            expires_on       BIGINT        NOT NULL,
                            used_on          BIGINT,
                            revoked_on       BIGINT,
                            accepted_user_id UUID,

                            CONSTRAINT uk_invitation_token_hash UNIQUE (token_hash),
                            CONSTRAINT ck_invitation_role CHECK (role IN ('ADMIN', 'EMPLOYEE')),
                            CONSTRAINT ck_invitation_expiry CHECK (expires_on > created_on)
);

-- one live invite per email per org
CREATE UNIQUE INDEX uk_invitation_live_email
    ON invitation (organization_id, LOWER(email))
    WHERE used_on IS NULL AND revoked_on IS NULL;

-- 4) organization_audit_log (insert-only)
CREATE TABLE organization_audit_log (
                                        id              UUID         NOT NULL PRIMARY KEY,
                                        organization_id UUID         NOT NULL REFERENCES organization (id),  -- no cascade; keep history
                                        actor_id        UUID,                                                -- no FK; history survives
                                        action          VARCHAR(40)  NOT NULL,
                                        details         TEXT,                                                -- no secrets/tokens/doc numbers
                                        created_on      BIGINT       NOT NULL
);

CREATE INDEX idx_org_audit_log_org_created
    ON organization_audit_log (organization_id, created_on DESC);