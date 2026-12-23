package com.ppossatto.notifications.fake;

import com.ppossatto.grpc.example.v1.CheckSkuRequest;
import com.ppossatto.grpc.example.v1.CheckSkuResponse;
import com.ppossatto.grpc.example.v1.ItemCatalogServiceGrpc.ItemCatalogServiceImplBase;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Catalog service in memory, without network: used by the integration tests and by the "local" profile.
 * It listens on the name given in the channel target ("in-process:NAME").
 */
@TestConfiguration(proxyBeanMethods = false)
@Import(InProcessChannels.class)
public class FakeCatalogServer {

    /** The catalog has every SKU except this one. */
    public static final String UNKNOWN_SKU = "SKU-UNKNOWN";

    /** The catalog answers this one as if it were down. */
    public static final String UNAVAILABLE_SKU = "SKU-UNAVAILABLE";

    private final List<CheckSkuRequest> requests = new CopyOnWriteArrayList<>();

    @Bean(initMethod = "start", destroyMethod = "shutdownNow")
    Server catalogServer(@Value("${spring.grpc.client.channel.catalog.target}") String target) {
        return InProcessServerBuilder.forName(target.replaceFirst("^in-process:", ""))
                .addService(new CatalogService())
                .build();
    }

    /** Requests received, to check what the adapter sends. */
    public List<CheckSkuRequest> requests() {
        return requests;
    }

    private final class CatalogService extends ItemCatalogServiceImplBase {

        @Override
        public void checkSku(CheckSkuRequest request, StreamObserver<CheckSkuResponse> observer) {
            requests.add(request);
            if (UNAVAILABLE_SKU.equals(request.getSku())) {
                observer.onError(Status.UNAVAILABLE.asRuntimeException());
                return;
            }
            boolean exists = !UNKNOWN_SKU.equals(request.getSku());
            observer.onNext(CheckSkuResponse.newBuilder().setExists(exists).build());
            observer.onCompleted();
        }
    }
}
