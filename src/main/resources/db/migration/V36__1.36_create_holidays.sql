CREATE TABLE holidays (
                          id              UUID PRIMARY KEY,
                          organization_id UUID        NOT NULL,
                          holiday_date    DATE        NOT NULL,
                          name            VARCHAR(120) NOT NULL,
                          created_by      UUID        NOT NULL,
                          created_on      BIGINT      NOT NULL,
                          updated_on      BIGINT,
                          CONSTRAINT uq_holidays_org_date UNIQUE (organization_id, holiday_date)
);

CREATE INDEX idx_holidays_org_date ON holidays (organization_id, holiday_date);