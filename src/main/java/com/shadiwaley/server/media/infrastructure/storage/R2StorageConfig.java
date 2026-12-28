package com.shadiwaley.server.media.infrastructure.storage;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;

@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties(R2StorageProperties.class)
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "r2")
public class R2StorageConfig {

    private final R2StorageProperties properties;

    @Bean
    public S3Client r2S3Client() {
        if (properties.getEndpoint() == null || properties.getEndpoint().isBlank()) {
            throw new IllegalStateException("Cloudflare R2 is configured as the active storage provider (app.storage.provider=r2), but app.storage.r2.endpoint is not configured. Please supply R2_ENDPOINT.");
        }
        if (properties.getAccessKey() == null || properties.getAccessKey().isBlank()) {
            throw new IllegalStateException("Cloudflare R2 is configured as the active storage provider (app.storage.provider=r2), but app.storage.r2.access-key is not configured. Please supply R2_ACCESS_KEY.");
        }
        if (properties.getSecretKey() == null || properties.getSecretKey().isBlank()) {
            throw new IllegalStateException("Cloudflare R2 is configured as the active storage provider (app.storage.provider=r2), but app.storage.r2.secret-key is not configured. Please supply R2_SECRET_KEY.");
        }

        return S3Client.builder()
                .endpointOverride(URI.create(properties.getEndpoint()))
                .credentialsProvider(
                        StaticCredentialsProvider.create(
                                AwsBasicCredentials.create(
                                        properties.getAccessKey(),
                                        properties.getSecretKey()
                                )
                        )
                )
                .region(Region.of(properties.getRegion() != null && !properties.getRegion().isBlank() ? properties.getRegion() : "auto"))
                .forcePathStyle(true)
                .build();
    }
}
