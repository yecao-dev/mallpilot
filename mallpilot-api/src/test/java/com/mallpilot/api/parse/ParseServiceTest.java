package com.mallpilot.api.parse;

import com.mallpilot.core.io.MallCsvLoader;
import com.mallpilot.core.model.MallData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Validation and mapping around the model, with the model replaced by a scripted fake. */
class ParseServiceTest {

    private static final MallData MALL = MallCsvLoader.load(Path.of("../data/test-mall"));
    private static final LocalTime NOW = LocalTime.of(17, 40);

    /** Plays back canned answers and records every validator verdict. */
    static class FakeParser implements TripParser {
        final List<ParseOutcome> script = new ArrayList<>();
        final List<Optional<String>> verdicts = new ArrayList<>();

        @Override
        public ParseOutcome parse(String text, LocalTime now, List<String> categories,
                                  java.util.function.Function<ParseOutcome.Submit, Optional<String>> validator) {
            for (ParseOutcome o : script) {
                if (!(o instanceof ParseOutcome.Submit s)) {
                    return o;
                }
                Optional<String> v = validator.apply(s);
                verdicts.add(v);
                if (v.isEmpty()) {
                    return s;
                }
            }
            return new ParseOutcome.Unsupported("gave up");
        }
    }

    FakeParser fake;
    java.util.Map<String, Long> counters;

    private ParseService service(TripParser parser, int perIp) {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.increment(anyString())).thenAnswer(i -> counters.merge(i.<String>getArgument(0), 1L, Long::sum));
        @SuppressWarnings("unchecked")
        ObjectProvider<TripParser> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(parser);
        return new ParseService(provider, redis, Clock.fixed(Instant.parse("2026-12-12T22:00:00Z"), ZoneOffset.UTC),
                MALL, perIp, 1000);
    }

    @BeforeEach
    void setUp() {
        fake = new FakeParser();
        counters = new java.util.HashMap<>();
    }

    private ParseResponse run(String text) {
        return service(fake, 5).parse(new ParseRequest(text, NOW, "F1-ENTRANCE-A"), "1.2.3.4");
    }

    @Test
    void validSubmitBecomesAPlanRequestWithCandidateStoresChosenByCode() {
        fake.script.add(new ParseOutcome.Submit(List.of(new ParseOutcome.NeedIntent("electronics", 15),
                new ParseOutcome.NeedIntent("food", null)), List.of(List.of("electronics", "food")), "19:00"));

        ParseResponse r = run("try headphones then eat, leave by 7");

        assertEquals("REQUEST", r.type());
        assertEquals(List.of("S01", "S06"), r.request().needs().get(0).candidates());
        assertEquals(List.of("S02", "S08"), r.request().needs().get(1).candidates());
        assertEquals(LocalTime.of(19, 0), r.request().deadline());
        assertEquals("F1-ENTRANCE-A", r.request().startNode());
    }

    @Test
    void inventedCategoryIsSentBackAndTheSecondTryIsAccepted() {
        fake.script.add(new ParseOutcome.Submit(List.of(new ParseOutcome.NeedIntent("burgers", null)), List.of(), "19:00"));
        fake.script.add(new ParseOutcome.Submit(List.of(new ParseOutcome.NeedIntent("food", null)), List.of(), "19:00"));

        ParseResponse r = run("buy a burger, leave at 7");

        assertEquals("REQUEST", r.type());
        assertTrue(fake.verdicts.getFirst().orElseThrow().contains("unknown category burgers"));
    }

    @Test
    void deadlineInThePastIsRejected() {
        fake.script.add(new ParseOutcome.Submit(List.of(new ParseOutcome.NeedIntent("food", null)), List.of(), "17:00"));
        assertEquals("UNSUPPORTED", run("eat, leave at 5").type());
        assertTrue(fake.verdicts.getFirst().orElseThrow().contains("not after the current time"));
    }

    @Test
    void duplicateCategoryAndUnknownOrderGroupAreRejected() {
        var svc = service(fake, 5);
        assertTrue(svc.validate(new ParseOutcome.Submit(List.of(new ParseOutcome.NeedIntent("food", null),
                new ParseOutcome.NeedIntent("food", null)), List.of(), "19:00"), NOW).isPresent());
        assertTrue(svc.validate(new ParseOutcome.Submit(List.of(new ParseOutcome.NeedIntent("food", null)),
                List.of(List.of("toys", "food")), "19:00"), NOW).isPresent());
    }

    @Test
    void followUpIsPassedThrough() {
        fake.script.add(new ParseOutcome.FollowUp("When do you need to leave?"));
        ParseResponse r = run("eat and look at Apple");
        assertEquals("FOLLOW_UP", r.type());
        assertEquals("When do you need to leave?", r.question());
    }

    @Test
    void noApiKeyMeans503AndTheFormStillWorks() {
        var e = assertThrows(ResponseStatusException.class,
                () -> service(null, 5).parse(new ParseRequest("eat", NOW, "F1-ENTRANCE-A"), "1.2.3.4"));
        assertEquals(503, e.getStatusCode().value());
    }

    @Test
    void sixthParseFromOneIpInADayIs429() {
        fake.script.add(new ParseOutcome.FollowUp("?"));
        var svc = service(fake, 5);
        for (int i = 0; i < 5; i++) {
            svc.parse(new ParseRequest("eat", NOW, "F1-ENTRANCE-A"), "1.2.3.4");
        }
        assertThrows(com.mallpilot.api.report.TooManyRequestsException.class,
                () -> svc.parse(new ParseRequest("eat", NOW, "F1-ENTRANCE-A"), "1.2.3.4"));
    }
}
