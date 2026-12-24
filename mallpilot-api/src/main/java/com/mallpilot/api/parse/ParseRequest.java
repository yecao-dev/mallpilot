package com.mallpilot.api.parse;

import java.time.LocalTime;

/** @param now the shopper's current time (the demo uses times on the demo date, so the client sends it) */
public record ParseRequest(String text, LocalTime now, String currentNode) {
}
