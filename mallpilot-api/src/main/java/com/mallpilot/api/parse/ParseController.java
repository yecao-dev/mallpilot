package com.mallpilot.api.parse;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** POST /api/parse: one sentence in, a ready-to-plan request (or a follow-up question) out. */
@RestController
@RequestMapping("/api")
public class ParseController {

    private final ParseService service;

    public ParseController(ParseService service) {
        this.service = service;
    }

    @PostMapping("/parse")
    public ParseResponse parse(@RequestBody ParseRequest body, HttpServletRequest http) {
        return service.parse(body, http.getRemoteAddr());
    }
}
