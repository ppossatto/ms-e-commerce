package com.ppossatto.notifications;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** Enforces the hexagonal architecture rules on every build. */
@AnalyzeClasses(packagesOf = ArchitectureTest.class, importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String BASE = "com.ppossatto.notifications";

    @ArchTest
    static final ArchRule domainIsPureJava = noClasses()
            .that()
            .resideInAPackage(BASE + ".domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    BASE + ".application..",
                    BASE + ".adapter..",
                    BASE + ".config..",
                    "org.springframework..",
                    "jakarta..",
                    "org.apache.avro..",
                    "com.ppossatto.events..",
                    "io.grpc..",
                    "com.google.protobuf..",
                    "com.ppossatto.grpc..");

    // allowEmptyShould: a service may not have use cases or adapters yet.
    @ArchTest
    static final ArchRule applicationDoesNotKnowAdaptersOrFrameworks = noClasses()
            .that()
            .resideInAPackage(BASE + ".application..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    BASE + ".adapter..",
                    BASE + ".config..",
                    "org.springframework..",
                    "jakarta..",
                    "org.apache.avro..",
                    "com.ppossatto.events..",
                    "io.grpc..",
                    "com.google.protobuf..",
                    "com.ppossatto.grpc..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule inboundAdaptersDoNotUseOutboundAdapters = noClasses()
            .that()
            .resideInAPackage(BASE + ".adapter.in..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage(BASE + ".adapter.out..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule outboundAdaptersDoNotUseInboundAdapters = noClasses()
            .that()
            .resideInAPackage(BASE + ".adapter.out..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage(BASE + ".adapter.in..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule adaptersTalkToDomainThroughPorts = noClasses()
            .that()
            .resideInAPackage(BASE + ".adapter..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage(BASE + ".application..");

    /** Other services are called only through gRPC. HTTP clients are only for third-party APIs. */
    @ArchTest
    static final ArchRule httpClientsAreOnlyForThirdPartyApis = noClasses()
            .that()
            .resideOutsideOfPackage(BASE + ".adapter.out.thirdparty..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "org.springframework.web.client..",
                    "org.springframework.web.service..",
                    "org.springframework.web.reactive.function.client..",
                    "java.net.http..");
}
