package com.mallpilot.api.parse;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Parser eval against the real Claude API (design doc section 8). Costs money, so it only runs when
 * ANTHROPIC_API_KEY is set: {@code ANTHROPIC_API_KEY=... ./mvnw -pl mallpilot-api test -Dtest=ClaudeParserEvalTest}.
 * Asserts structure, never wording. Record the pass rate in the README.
 */
@Tag("eval")
@EnabledIfEnvironmentVariable(named = "ANTHROPIC_API_KEY", matches = ".+")
class ClaudeParserEvalTest {

    private static final List<String> CATEGORIES = List.of("electronics", "food", "clothing", "toys", "beauty");
    private static final LocalTime NOW = LocalTime.of(17, 40);

    private final TripParser parser = new ClaudeTripParser(AnthropicOkHttpClient.fromEnv(),
            System.getenv().getOrDefault("MALLPILOT_CLAUDE_MODEL", "claude-haiku-5-5"));

    private ParseOutcome parse(String text) {
        return parser.parse(text, NOW, CATEGORIES, s -> Optional.empty());
    }

    /** text | expected kind | categories in order (semicolon-separated) | deadline */
    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "Try headphones first, then eat. Leave by 7pm.   | SUBMIT    | electronics;food | 19:00",
            "Eat first, then buy clothes, leaving at 8:30pm. | SUBMIT    | food;clothing    | 20:30",
            "Only 25 minutes left, want a pair of socks.     | SUBMIT    | clothing         | 18:05",
            "Want to eat and maybe look at Apple.            | FOLLOW_UP |                  | ",
            "Just browsing around.                           | FOLLOW_UP |                  | ",
    })
    void structuredOutputMatches(String text, String kind, String cats, String deadline) {
        ParseOutcome out = parse(text.strip());
        if (kind.strip().equals("FOLLOW_UP")) {
            assertTrue(out instanceof ParseOutcome.FollowUp || out instanceof ParseOutcome.Unsupported, out.toString());
            return;
        }
        ParseOutcome.Submit s = assertInstanceOf(ParseOutcome.Submit.class, out);
        assertEquals(List.of(cats.strip().split(";")), s.needs().stream().map(ParseOutcome.NeedIntent::category).toList());
        assertEquals(deadline.strip(), s.deadline());
    }
}
