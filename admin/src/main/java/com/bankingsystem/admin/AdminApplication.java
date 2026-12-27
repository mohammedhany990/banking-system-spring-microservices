package com.bankingsystem.admin;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * The admin area's backend. It owns no data: it reads and writes through the services that own
 * accounts, customers, loans, cards, transactions and users, with the administrator's own token
 * forwarded, so each of those services checks the role itself.
 */
@SpringBootApplication(scanBasePackages = "com.bankingsystem")
@EnableDiscoveryClient
@EnableFeignClients
public class AdminApplication {
    public static void main(String[] args) {
        SpringApplication.run(AdminApplication.class, args);
    }
}
