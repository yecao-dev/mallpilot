package com.mallpilot.api.parse;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** Turns one free-text sentence into a structured trip request. The LLM lives behind this interface. */
public interface TripParser {

    /**
     * @param validator returns an error message if a Submit is not acceptable; the parser shows the error
     *                  to the model and lets it try once more
     */
    ParseOutcome parse(String text, LocalTime now, List<String> categories,
                       Function<ParseOutcome.Submit, Optional<String>> validator);
}
