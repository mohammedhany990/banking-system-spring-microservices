package com.bankingsystem.admin.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import feign.Feign;
import feign.codec.EncodeException;
import feign.codec.Encoder;
import feign.hc5.ApacheHttp5Client;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.openfeign.support.SpringMvcContract;

import com.bankingsystem.admin.dto.UserStatusRequest;
import com.bankingsystem.contract.ApiResponse;

class UserAdminClientPatchTest {

    @Test
    void userStatusRequestUsesHttpPatchAndPreservesReason() throws IOException {
        AtomicReference<String> method = new AtomicReference<>();
        AtomicReference<String> path = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/admin/users/108/status", exchange -> {
            method.set(exchange.getRequestMethod());
            path.set(exchange.getRequestURI().getPath());
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            ObjectMapper mapper = new ObjectMapper();
            Encoder encoder = (value, bodyType, template) -> {
                template.header("Content-Type", "application/json");
                try {
                    template.body(mapper.writeValueAsBytes(value), StandardCharsets.UTF_8);
                } catch (JsonProcessingException exception) {
                    throw new EncodeException("Failed to encode UserStatusRequest", exception);
                }
            };
            UserAdminClient client = Feign.builder()
                    .client(new ApacheHttp5Client())
                    .contract(new SpringMvcContract())
                    .encoder(encoder)
                    .decoder((response, type) -> ApiResponse.builder().success(true).build())
                    .target(UserAdminClient.class, "http://127.0.0.1:" + server.getAddress().getPort()
                            + "/api/v1/admin");

            client.setStatus(108L, new UserStatusRequest(false, "Suspicious login reported"));

            assertEquals("PATCH", method.get());
            assertEquals("/api/v1/admin/users/108/status", path.get());
            JsonNode sent = mapper.readTree(body.get());
            assertEquals(false, sent.get("active").asBoolean());
            assertEquals("Suspicious login reported", sent.get("reason").asText());
        } finally {
            server.stop(0);
        }
    }
}
