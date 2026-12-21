package com.mallpilot.api.parse;

import com.mallpilot.api.plan.PlanRequest;
import com.mallpilot.api.report.TooManyRequestsException;
import com.mallpilot.core.model.MallData;
import com.mallpilot.core.model.Store;
import com.mallpilot.core.solver.PlanMode;
import com.mallpilot.core.solver.TripRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Sentence -> validated PlanRequest. The model only fills in categories, order and deadline; this class
 * checks every field and then picks candidate stores itself from the map data.
 *
 * <p>Cost control: the API key stays on the server, each IP gets {@code per-ip-per-day} parses, and the
 * whole site gets {@code daily-limit}. Past either limit the form still works.
 */
@Service
public class ParseService {

    private final ObjectProvider<TripParser> parser;
    private final StringRedisTemplate redis;
    private final Clock clock;
    private final Map<String, List<String>> storesByCategory;
    private final int perIpPerDay;
    private final int dailyLimit;

    public ParseService(ObjectProvider<TripParser> parser, StringRedisTemplate redis, Clock clock, MallData mall,
                        @Value("${mallpilot.claude.per-ip-per-day:5}") int perIpPerDay,
                        @Value("${mallpilot.claude.daily-limit:200}") int dailyLimit) {
        this.parser = parser;
        this.redis = redis;
        this.clock = clock;
        this.storesByCategory = mall.stores().stream().collect(Collectors.groupingBy(Store::category,
                LinkedHashMap::new, Collectors.mapping(Store::id, Collectors.toList())));
        this.perIpPerDay = perIpPerDay;
        this.dailyLimit = dailyLimit;
    }

    public ParseResponse parse(ParseRequest body, String ip) {
        TripParser p = parser.getIfAvailable();
        if (p == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Sentence parsing is not configured on this server. Use the form.");
        }
        if (body.text() == null || body.text().isBlank() || body.text().length() > 300) {
            throw new IllegalArgumentException("text must be 1-300 characters");
        }
        if (body.now() == null || body.currentNode() == null) {
            throw new IllegalArgumentException("now and currentNode are required");
        }
        String day = LocalDate.now(clock).toString();
        count("rl:parse:" + ip + ":" + day, perIpPerDay, "Daily limit for sentence parsing reached. Use the form.");
        count("cost:parse:" + day, dailyLimit, "The site's daily AI budget is used up. Use the form.");

        List<String> categories = List.copyOf(storesByCategory.keySet());
        ParseOutcome out = p.parse(body.text().strip(), body.now(), categories, s -> validate(s, body.now()));
        return switch (out) {
            case ParseOutcome.FollowUp f -> ParseResponse.followUp(f.question());
            case ParseOutcome.Unsupported u -> ParseResponse.unsupported(u.message());
            case ParseOutcome.Submit s -> ParseResponse.request(toPlanRequest(s, body));
        };
    }

    private void count(String key, int limit, String message) {
        Long n = redis.opsForValue().increment(key);
        if (n != null && n == 1L) {
            redis.expire(key, Duration.ofDays(1));
        }
        if (n != null && n > limit) {
            throw new TooManyRequestsException(message);
        }
    }

    /** Every rule the model's output must pass. Returned text goes back to the model, so keep it plain. */
    Optional<String> validate(ParseOutcome.Submit s, LocalTime now) {
        if (s.needs().isEmpty()) {
            return Optional.of("needs is empty; if nothing fits a category, call ask_follow_up instead");
        }
        if (s.needs().size() > TripRequest.MAX_GROUPS) {
            return Optional.of("at most " + TripRequest.MAX_GROUPS + " needs");
        }
        Set<String> seen = new HashSet<>();
        for (ParseOutcome.NeedIntent n : s.needs()) {
            if (!storesByCategory.containsKey(n.category())) {
                return Optional.of("unknown category " + n.category() + "; use one of " + storesByCategory.keySet());
            }
            if (!seen.add(n.category())) {
                return Optional.of("category " + n.category() + " appears twice");
            }
            if (n.dwellMin() != null && (n.dwellMin() < 1 || n.dwellMin() > 180)) {
                return Optional.of("dwellMin must be between 1 and 180");
            }
        }
        for (List<String> chain : s.order()) {
            for (String g : chain) {
                if (!seen.contains(g)) {
                    return Optional.of("order mentions " + g + ", which is not one of the needs");
                }
            }
        }
        LocalTime deadline;
        try {
            deadline = LocalTime.parse(s.deadline());
        } catch (DateTimeParseException | NullPointerException e) {
            return Optional.of("deadline must be HH:mm");
        }
        if (!deadline.isAfter(now)) {
            return Optional.of("deadline " + s.deadline() + " is not after the current time " + now);
        }
        return Optional.empty();
    }

    private PlanRequest toPlanRequest(ParseOutcome.Submit s, ParseRequest body) {
        List<PlanRequest.NeedDto> needs = s.needs().stream().map(n -> new PlanRequest.NeedDto(n.category(),
                storesByCategory.get(n.category()).stream().limit(TripRequest.MAX_CANDIDATES).toList(),
                n.dwellMin())).toList();
        return new PlanRequest(body.currentNode(), body.currentNode(), body.now(), LocalTime.parse(s.deadline()),
                needs, s.order(), Set.of(), PlanMode.PLAN_AHEAD, false);
    }
}
