package com.bankingsystem.apigateway;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import reactor.core.publisher.Mono;

/**
 * Decides what address the rest of the bank is allowed to believe the caller came from.
 *
 * A forwarding header is written by the caller as easily as by a proxy, so nothing arriving from
 * outside is read: the address is the connection's own peer. Only when that peer is a proxy this
 * deployment trusts is the address the proxy reported taken instead, and only if it is a plain IP
 * literal. The request then carries exactly one address, the one decided here, and every other
 * forwarding header is removed so nothing downstream has to choose between them.
 */
@Component
public class ClientIpWebFilter implements WebFilter, Ordered {

    static final String CLIENT_IP_HEADER = "X-Client-IP";

    static final String PROXY_CLIENT_IP_HEADER = "X-Real-IP";

    private static final List<String> CLAIMABLE_HEADERS = List.of(
            "X-Forwarded-For",
            "Forwarded",
            PROXY_CLIENT_IP_HEADER,
            CLIENT_IP_HEADER);

    private final List<Cidr> trustedProxies;

    public ClientIpWebFilter(
            @Value("${banking.edge.trusted-proxies:127.0.0.1/32,::1/128,10.0.0.0/8,172.16.0.0/12,192.168.0.0/16}") String trustedProxies) {
        this.trustedProxies = parse(trustedProxies);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String address = clientAddress(exchange);
        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> {
                    CLAIMABLE_HEADERS.forEach(headers::remove);
                    if (address != null) {
                        headers.set(CLIENT_IP_HEADER, address);
                    }
                })
                .build();
        return chain.filter(exchange.mutate().request(request).build());
    }

    String clientAddress(ServerWebExchange exchange) {
        InetAddress peer = addressOf(exchange.getRequest().getRemoteAddress());
        if (peer == null) {
            return null;
        }
        if (isTrustedProxy(peer)) {
            InetAddress reported = literal(firstValue(
                    exchange.getRequest().getHeaders().getFirst(PROXY_CLIENT_IP_HEADER)));
            if (reported != null) {
                return reported.getHostAddress();
            }
        }
        return peer.getHostAddress();
    }

    private boolean isTrustedProxy(InetAddress peer) {
        return trustedProxies.stream().anyMatch(cidr -> cidr.contains(peer.getAddress()));
    }

    private static InetAddress addressOf(InetSocketAddress socketAddress) {
        return socketAddress == null ? null : socketAddress.getAddress();
    }

    private static String firstValue(String header) {
        if (!StringUtils.hasText(header)) {
            return null;
        }
        int comma = header.indexOf(',');
        return (comma < 0 ? header : header.substring(0, comma)).trim();
    }

    /** An IP literal, or null. Never a name: resolving one would be a lookup a caller controls. */
    static InetAddress literal(String candidate) {
        if (!StringUtils.hasText(candidate)) {
            return null;
        }
        String value = candidate.trim();
        if (value.startsWith("[") && value.endsWith("]")) {
            value = value.substring(1, value.length() - 1);
        }
        if (value.isEmpty() || value.length() > 45 || !value.matches("[0-9a-fA-F:.]+")) {
            return null;
        }
        boolean ipv6 = value.indexOf(':') >= 0;
        if (!ipv6 && !value.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            return null;
        }
        try {
            return InetAddress.getByName(value);
        } catch (UnknownHostException e) {
            return null;
        }
    }

    private static List<Cidr> parse(String configured) {
        List<Cidr> blocks = new ArrayList<>();
        if (configured == null) {
            return blocks;
        }
        for (String entry : configured.split(",")) {
            String trimmed = entry.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String address = trimmed;
            int bits = -1;
            int slash = trimmed.indexOf('/');
            if (slash >= 0) {
                address = trimmed.substring(0, slash).trim();
                try {
                    bits = Integer.parseInt(trimmed.substring(slash + 1).trim());
                } catch (NumberFormatException e) {
                    continue;
                }
            }
            InetAddress parsed = literal(address);
            if (parsed == null) {
                continue;
            }
            byte[] network = parsed.getAddress();
            int width = network.length * 8;
            if (bits < 0) {
                bits = width;
            }
            if (bits > width) {
                continue;
            }
            blocks.add(new Cidr(network, bits));
        }
        return blocks;
    }

    private record Cidr(byte[] network, int bits) {

        boolean contains(byte[] address) {
            if (address.length != network.length) {
                return false;
            }
            int remaining = bits;
            for (int i = 0; i < network.length && remaining > 0; i++) {
                int take = Math.min(8, remaining);
                int mask = (0xFF << (8 - take)) & 0xFF;
                if ((address[i] & mask) != (network[i] & mask)) {
                    return false;
                }
                remaining -= take;
            }
            return true;
        }
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
