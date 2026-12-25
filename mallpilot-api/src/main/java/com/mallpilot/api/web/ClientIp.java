package com.mallpilot.api.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Who is calling, for per-IP limits. Behind a hosting platform's proxy, getRemoteAddr() is the proxy, so all
 * visitors would share one limit; the platform puts the real address in a header instead. The header is read
 * only when configured, because without such a proxy a client could write any address into it.
 */
@Component
public class ClientIp {

    private final String header;

    public ClientIp(@Value("${mallpilot.web.client-ip-header:}") String header) {
        this.header = header.strip();
    }

    public String of(HttpServletRequest request) {
        String fromProxy = header.isEmpty() ? null : request.getHeader(header);
        return fromProxy == null || fromProxy.isBlank() ? request.getRemoteAddr() : fromProxy.strip();
    }
}
