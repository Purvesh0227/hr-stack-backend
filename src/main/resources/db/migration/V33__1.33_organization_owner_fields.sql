-- V33: owner details for self-registered organizations
ALTER TABLE organization
    ADD COLUMN owner_first_name VARCHAR(100),
    ADD COLUMN owner_last_name  VARCHAR(100),
    ADD COLUMN owner_email      VARCHAR(255);

CREATE INDEX idx_organization_owner_email
    ON organization (LOWER(owner_email));