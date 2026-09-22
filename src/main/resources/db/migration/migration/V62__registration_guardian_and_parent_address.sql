ALTER TABLE otp_session
    ADD COLUMN guardian_name VARCHAR(150);

ALTER TABLE parent_profile
    ADD COLUMN address VARCHAR(500),
    ADD COLUMN pincode VARCHAR(10);

ALTER TABLE user_profile
    ALTER COLUMN blood_group TYPE VARCHAR(20);
