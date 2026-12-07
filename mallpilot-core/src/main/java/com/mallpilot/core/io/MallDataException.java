package com.mallpilot.core.io;

/** Thrown when the CSV files are missing, malformed, or inconsistent with each other. */
public class MallDataException extends RuntimeException {
    public MallDataException(String message) {
        super(message);
    }

    public MallDataException(String message, Throwable cause) {
        super(message, cause);
    }
}
