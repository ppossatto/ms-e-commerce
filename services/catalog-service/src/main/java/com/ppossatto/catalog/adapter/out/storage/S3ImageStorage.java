package com.ppossatto.catalog.adapter.out.storage;

import com.ppossatto.catalog.domain.model.DependencyException;
import com.ppossatto.catalog.domain.model.DependencyException.Kind;
import com.ppossatto.catalog.domain.model.ImageFile;
import com.ppossatto.catalog.domain.model.ImageType;
import com.ppossatto.catalog.domain.port.out.ImageStorage;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.SocketTimeoutException;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.ApiCallAttemptTimeoutException;
import software.amazon.awssdk.core.exception.ApiCallTimeoutException;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.exception.SdkServiceException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;

/** The files are in RustFS, which speaks the S3 protocol (ADR 0003). */
@Component
class S3ImageStorage implements ImageStorage {

    private static final Logger LOG = LoggerFactory.getLogger(S3ImageStorage.class);

    /** The key has a random id, so the file behind a URL never changes. */
    private static final String CACHE_FOREVER = "public, max-age=31536000, immutable";

    private final S3Client s3;
    private final MeterRegistry metrics;
    private final String bucket;

    S3ImageStorage(S3Client s3, MeterRegistry metrics, @Value("${app.storage.s3.bucket}") String bucket) {
        this.s3 = s3;
        this.metrics = metrics;
        this.bucket = bucket;
    }

    @Override
    public void store(String key, ImageType type, ImageFile file) {
        try {
            s3.putObject(
                    request -> request.bucket(bucket).key(key).cacheControl(CACHE_FOREVER),
                    RequestBody.fromContentProvider(() -> open(file), file.size(), type.contentType()));
        } catch (SdkException e) {
            throw translate(e);
        }
    }

    @Override
    public void delete(String key) {
        try {
            s3.deleteObject(request -> request.bucket(bucket).key(key));
        } catch (SdkException e) {
            LOG.error("A file without use stays in the storage: bucket={} key={}", bucket, key, e);
            if (translate(e) instanceof DependencyException failure) {
                // The same metric as ErrorReporter: this error does not reach it
                String kind = failure.kind().name().toLowerCase(Locale.ROOT);
                metrics.counter("dependency.errors", "dependency", failure.dependency(), "kind", kind)
                        .increment();
            }
        }
    }

    private static InputStream open(ImageFile file) {
        try {
            return file.content().open();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** ADR 0016. Anything else is an error of ours: a wrong bucket, a wrong secret... */
    private static RuntimeException translate(SdkException e) {
        return switch (e) {
            case ApiCallTimeoutException _, ApiCallAttemptTimeoutException _ -> failure(Kind.TIMEOUT, e);
            case SdkServiceException answer
            when answer.statusCode() == 503 || answer.statusCode() == 429 -> failure(Kind.UNAVAILABLE, e);
            case SdkServiceException answer when answer.statusCode() >= 500 -> failure(Kind.INVALID_RESPONSE, e);
            case SdkException _ when e.getCause() instanceof SocketTimeoutException -> failure(Kind.TIMEOUT, e);
            case SdkException _ when e.getCause() instanceof IOException -> failure(Kind.UNAVAILABLE, e);
            default -> e;
        };
    }

    private static DependencyException failure(Kind kind, SdkException cause) {
        return new DependencyException("storage", kind, cause);
    }
}
