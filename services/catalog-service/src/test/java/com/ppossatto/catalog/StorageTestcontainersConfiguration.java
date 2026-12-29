package com.ppossatto.catalog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import software.amazon.awssdk.services.s3.S3Client;

/** RustFS with the bucket of the images. Import it only in the tests that use the storage. */
@TestConfiguration(proxyBeanMethods = false)
public class StorageTestcontainersConfiguration {

    private static final int PORT = 9000;

    /** The one of the local environment. */
    private static final Path POLICY = Path.of("../../infra/data/rustfs/init/catalog-policy.json");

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
            registry.add("STORAGE_PUBLIC_URL", () -> urlOf(rustFs) + "/catalog");
        };
    }

    /** What infra/data/rustfs/init/buckets.sh does. */
    @Bean
    ApplicationRunner createBucket(S3Client s3) throws IOException {
        String policy = Files.readString(POLICY);
        return _ -> {
            s3.createBucket(request -> request.bucket("catalog"));
            s3.putBucketPolicy(request -> request.bucket("catalog").policy(policy));
        };
    }

    private static String urlOf(GenericContainer<?> rustFs) {
        return "http://%s:%d".formatted(rustFs.getHost(), rustFs.getMappedPort(PORT));
    }
}
