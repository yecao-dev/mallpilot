package com.mallpilot.api.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientIpTest {

    private static MockHttpServletRequest request(String remoteAddr, String realIp) {
        MockHttpServletRequest r = new MockHttpServletRequest();
        r.setRemoteAddr(remoteAddr);
        if (realIp != null) {
            r.addHeader("X-Real-IP", realIp);
        }
        return r;
    }

    @Test
    void headerIsIgnoredUnlessConfigured() {
        assertEquals("10.0.0.1", new ClientIp("").of(request("10.0.0.1", "203.0.113.9")));
    }

    @Test
    void configuredHeaderWinsAndMissingHeaderFallsBack() {
        ClientIp ip = new ClientIp("X-Real-IP");
        assertEquals("203.0.113.9", ip.of(request("10.0.0.1", "203.0.113.9")));
        assertEquals("10.0.0.1", ip.of(request("10.0.0.1", null)));
    }
}
