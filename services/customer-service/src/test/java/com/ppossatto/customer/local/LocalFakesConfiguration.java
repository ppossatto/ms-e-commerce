package com.ppossatto.customer.local;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Profile;

/** Starts every in-memory gRPC server of the "fake" package when the "local" profile is active. */
@Profile("local")
@TestConfiguration(proxyBeanMethods = false)
@ComponentScan("com.ppossatto.customer.fake")
public class LocalFakesConfiguration {}
