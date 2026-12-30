package com.ppossatto.customer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import software.amazon.awssdk.services.s3.S3Client;

/** RustFS with the private bucket of the documents. Import it only in the tests that use the storage. */
@TestConfiguration(proxyBeanMethods = false)
public class StorageTestcontainersConfiguration {

    private static final int PORT = 9000;

    /** Same version as infra/compose.yaml. */
    @Bean
    GenericContainer<?> rustFs(
            @Value("${app.storage.s3.access-key}") String accessKey,
            @Value("${app.storage.s3.secret-key}") String secretKey) {
        return new GenericContainer<>("rustfs/rustfs:1.0.4")
                .withEnv("RUSTFS_ACCESS_KEY", accessKey)
                .withEnv("RUSTFS_SECRET_KEY", secretKey)
                .withExposedPorts(PORT)
                .waitingFor(Wait.forHttp("/health/ready").forPort(PORT));
    }

    @Bean
    DynamicPropertyRegistrar rustFsUrl(GenericContainer<?> rustFs) {
        return registry -> {
            registry.add("RUSTFS_S3_URL", () -> urlOf(rustFs));
            registry.add("RUSTFS_PUBLIC_URL", () -> urlOf(rustFs));
        };
    }

    private static String urlOf(GenericContainer<?> rustFs) {
        return "http://%s:%d".formatted(rustFs.getHost(), rustFs.getMappedPort(PORT));
    }

    /** What infra/data/rustfs/init/buckets.sh does. */
    @Bean
    ApplicationRunner createBucket(S3Client s3, @Value("${app.storage.s3.bucket}") String bucket) {
        return _ -> s3.createBucket(request -> request.bucket(bucket));
    }
}
