package com.ppossatto.customer.adapter.out.storage;

import com.ppossatto.customer.domain.model.ApplicationDocument;
import com.ppossatto.customer.domain.model.DependencyException;
import com.ppossatto.customer.domain.model.DependencyException.Kind;
import com.ppossatto.customer.domain.model.DocumentLink;
import com.ppossatto.customer.domain.model.FileType;
import com.ppossatto.customer.domain.model.UploadedFile;
import com.ppossatto.customer.domain.port.out.DocumentStorage;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.ApiCallAttemptTimeoutException;
import software.amazon.awssdk.core.exception.ApiCallTimeoutException;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.exception.SdkServiceException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

/** The files are in a private bucket of RustFS, which speaks the S3 protocol (ADR 0020). */
@Component
class S3DocumentStorage implements DocumentStorage {

    private static final Logger LOG = LoggerFactory.getLogger(S3DocumentStorage.class);
    private static final Duration LINK_DURATION = Duration.ofMinutes(5);

    private final S3Client s3;
    private final S3Presigner presigner;
    private final MeterRegistry metrics;
    private final String bucket;

    S3DocumentStorage(
            S3Client s3,
            S3Presigner presigner,
            MeterRegistry metrics,
            @Value("${app.storage.s3.bucket}") String bucket) {
        this.s3 = s3;
        this.presigner = presigner;
        this.metrics = metrics;
        this.bucket = bucket;
    }

    @Override
    public void store(String key, FileType type, UploadedFile file) {
        try {
            s3.putObject(
                    request -> request.bucket(bucket).key(key).cacheControl("no-store"),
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
            LOG.error("A document without use stays in the storage: bucket={} key={}", bucket, key, e);
            if (translate(e) instanceof DependencyException failure) {
                // The same metric as ErrorReporter: this error does not reach it
                String kind = failure.kind().name().toLowerCase(Locale.ROOT);
                metrics.counter("dependency.errors", "dependency", failure.dependency(), "kind", kind)
                        .increment();
            }
        }
    }

    /** The name and "attachment" are part of the signature, so nobody can change them in the link. */
    @Override
    public DocumentLink link(ApplicationDocument document) {
        String download = ContentDisposition.attachment()
                .filename(document.fileName(), StandardCharsets.UTF_8)
                .build()
                .toString();
        PresignedGetObjectRequest signed = presigner.presignGetObject(link -> link.signatureDuration(LINK_DURATION)
                .getObjectRequest(
                        file -> file.bucket(bucket).key(document.objectKey()).responseContentDisposition(download)));
        return new DocumentLink(URI.create(signed.url().toString()), signed.expiration());
    }

    private static InputStream open(UploadedFile file) {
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
