package com.ppossatto.notifications.config;

import com.ppossatto.grpc.example.v1.ItemCatalogServiceGrpc.ItemCatalogServiceBlockingStub;
import org.springframework.context.annotation.Configuration;
import org.springframework.grpc.client.ImportGrpcClients;

/** One @ImportGrpcClients per service called. The target is a channel of spring.grpc.client.channel. */
@Configuration(proxyBeanMethods = false)
@ImportGrpcClients(target = "catalog", types = ItemCatalogServiceBlockingStub.class)
public class GrpcClientConfig {}
