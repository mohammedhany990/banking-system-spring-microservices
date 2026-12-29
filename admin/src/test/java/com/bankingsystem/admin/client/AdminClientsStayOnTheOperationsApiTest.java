package com.bankingsystem.admin.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * The console calls the operations API and nothing else.
 *
 * That is what keeps a staff action off a customer path: the operator's own token travels with
 * every call this service makes, so a client pointed at a customer endpoint would carry a person's
 * token into a customer's API - the defect that reached the treasury screen, the loan payout and
 * the audit record before it was fixed. This test reads every client in the package, so the next
 * one added fails here instead of quietly widening the console's reach.
 */
class AdminClientsStayOnTheOperationsApiTest {

    private static final String OPERATIONS_API = "/api/v1/admin";

    @Test
    void everyClientTheConsoleCallsIsAnOperationsClient() throws Exception {
        List<String> offenders = new ArrayList<>();
        int seen = 0;
        for (Class<?> client : clientsInThisPackage()) {
            FeignClient annotation = client.getAnnotation(FeignClient.class);
            if (annotation == null) {
                continue;
            }
            seen++;
            if (!annotation.path().startsWith(OPERATIONS_API)) {
                offenders.add(client.getSimpleName() + " calls " + annotation.name() + " at " + annotation.path());
            }
        }

        assertThat(seen).as("the console's Feign clients are found").isGreaterThan(0);
        assertThat(offenders)
                .as("a console client outside %s would carry the operator's token onto a customer path",
                        OPERATIONS_API)
                .isEmpty();
    }

    private List<Class<?>> clientsInThisPackage() throws Exception {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources("classpath*:com/bankingsystem/admin/client/*.class");
        List<Class<?>> clients = new ArrayList<>();
        for (Resource resource : resources) {
            String name = resource.getFilename();
            if (name == null || name.contains("$")) {
                continue;
            }
            clients.add(Class.forName("com.bankingsystem.admin.client." + name.replace(".class", "")));
        }
        return clients;
    }
}
