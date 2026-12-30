package com.ppossatto.customer.config;

import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** Client of RustFS. It connects with the first request, so the service also starts without it. */
@Configuration(proxyBeanMethods = false)
public class StorageConfig {

    private static final Region REGION = Region.US_EAST_1; // RustFS does not use it, but the signature needs one

    /** @param timeout of a whole operation, with its retries */
    @Bean
    public S3Client s3Client(
            @Value("${app.storage.s3.endpoint}") URI endpoint,
            @Value("${app.storage.s3.access-key}") String accessKey,
            @Value("${app.storage.s3.secret-key}") String secretKey,
            @Value("${app.storage.s3.timeout}") Duration timeout) {
        return S3Client.builder()
                .endpointOverride(endpoint)
                .forcePathStyle(true) // http://host/bucket/key: the default needs a DNS name for each bucket
                .region(REGION)
                .credentialsProvider(credentials(accessKey, secretKey))
                .httpClientBuilder(UrlConnectionHttpClient.builder()
                        .connectionTimeout(Duration.ofSeconds(2))
                        .socketTimeout(timeout))
                .overrideConfiguration(calls -> calls.apiCallTimeout(timeout))
                .build();
    }

    /**
     * It signs links without calling RustFS.
     *
     * @param publicEndpoint the address that the browser uses: the signature is only valid for that host
     */
    @Bean
    public S3Presigner s3Presigner(
            @Value("${app.storage.s3.public-endpoint}") URI publicEndpoint,
            @Value("${app.storage.s3.access-key}") String accessKey,
            @Value("${app.storage.s3.secret-key}") String secretKey) {
        return S3Presigner.builder()
                .endpointOverride(publicEndpoint)
                .serviceConfiguration(
                        S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .region(REGION)
                .credentialsProvider(credentials(accessKey, secretKey))
                .build();
    }

    private static StaticCredentialsProvider credentials(String accessKey, String secretKey) {
        return StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey));
    }
}
