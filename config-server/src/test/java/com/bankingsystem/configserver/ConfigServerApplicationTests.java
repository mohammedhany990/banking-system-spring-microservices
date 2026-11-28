package com.bankingsystem.configserver;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.cloud.config.server.native.search-locations=classpath:/"})
class ConfigServerApplicationTests {

    @Test
    void contextLoads() {
    }
}
