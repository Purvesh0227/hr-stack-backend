-- V32: store the invited person's name on the invitation
ALTER TABLE invitation
    ADD COLUMN first_name VARCHAR(100),
    ADD COLUMN last_name  VARCHAR(100);