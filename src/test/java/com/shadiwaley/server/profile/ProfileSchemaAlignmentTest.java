package com.shadiwaley.server.profile;

import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import jakarta.persistence.Column;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class ProfileSchemaAlignmentTest {

    @Test
    void bloodGroupModelAndMigrationSupportApiValues() throws Exception {
        Column column = UserProfile.class.getDeclaredField("bloodGroup").getAnnotation(Column.class);
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/migration/V62__registration_guardian_and_parent_address.sql"));

        assertThat(column.length()).isEqualTo(20);
        assertThat(migration).contains("ALTER COLUMN blood_group TYPE VARCHAR(20)");
        assertThat("AB_POSITIVE".length()).isLessThanOrEqualTo(column.length());
    }
}
