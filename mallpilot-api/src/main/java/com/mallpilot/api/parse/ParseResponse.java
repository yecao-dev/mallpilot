package com.mallpilot.api.parse;

import com.mallpilot.api.plan.PlanRequest;

/** type = REQUEST (with request), FOLLOW_UP (with question) or UNSUPPORTED (with message). */
public record ParseResponse(String type, PlanRequest request, String question, String message) {

    static ParseResponse request(PlanRequest r) {
        return new ParseResponse("REQUEST", r, null, null);
    }

    static ParseResponse followUp(String q) {
        return new ParseResponse("FOLLOW_UP", null, q, null);
    }

    static ParseResponse unsupported(String m) {
        return new ParseResponse("UNSUPPORTED", null, null, m);
    }
}
