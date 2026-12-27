package com.bankingsystem.apigateway;

import java.net.InetSocketAddress;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

/**
 * Works out who is calling and writes that into X-Client-Ip, after dropping whatever the caller
 * sent under that name.
 *
 * The address of the connection is the honest one, and it is what is used unless that connection
 * comes from inside the stack. In front of this gateway sits nginx, so every call from the
 * browser arrives from the proxy's own address; for those calls the address nginx recorded for
 * the connection it accepted is the caller. A caller reaching the gateway directly from outside
 * is taken at the address of its own connection, so it cannot pick its own answer.
 */
@Component
public class ClientAddressFilter implements GlobalFilter, Ordered {

    static final String CLIENT_IP = "X-Client-Ip";
    static final String REAL_IP = "X-Real-IP";
    static final String FORWARDED_FOR = "X-Forwarded-For";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String address = clientAddress(exchange.getRequest());
        ServerHttpRequest mutated = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(CLIENT_IP);
                    if (address != null) {
                        headers.set(CLIENT_IP, address);
                    }
                })
                .build();
        return chain.filter(exchange.mutate().request(mutated).build());
    }

    static String clientAddress(ServerHttpRequest request) {
        InetSocketAddress peer = request.getRemoteAddress();
        String peerAddress = peer == null || peer.getAddress() == null ? null : peer.getAddress().getHostAddress();
        if (peerAddress == null) {
            return null;
        }
        if (!isInsideTheStack(peerAddress)) {
            return peerAddress;
        }
        String recorded = firstPresent(request.getHeaders().getFirst(REAL_IP), lastHop(request));
        return recorded == null ? peerAddress : recorded;
    }

    private static String lastHop(ServerHttpRequest request) {
        String forwarded = request.getHeaders().getFirst(FORWARDED_FOR);
        if (forwarded == null || forwarded.isBlank()) {
            return null;
        }
        String[] hops = forwarded.split(",");
        String last = hops[hops.length - 1].trim();
        return last.isEmpty() ? null : last;
    }

    private static String firstPresent(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank()) {
                return candidate.trim();
            }
        }
        return null;
    }

    static boolean isInsideTheStack(String address) {
        if (address.startsWith("127.") || address.startsWith("10.") || address.startsWith("192.168.")
                || address.startsWith("169.254.") || address.equals("0:0:0:0:0:0:0:1")
                || address.startsWith("fc") || address.startsWith("fd") || address.startsWith("fe80")) {
            return true;
        }
        if (!address.startsWith("172.")) {
            return false;
        }
        String[] parts = address.split("\\.");
        if (parts.length != 4) {
            return false;
        }
        try {
            int second = Integer.parseInt(parts[1]);
            return second >= 16 && second <= 31;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    @Override
    public int getOrder() {
        return -120;
    }
}
