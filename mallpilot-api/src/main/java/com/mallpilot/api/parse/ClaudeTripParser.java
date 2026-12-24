package com.mallpilot.api.parse;

import com.anthropic.client.AnthropicClient;
import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolChoiceAuto;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUseBlock;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Claude tool use: the model must answer by calling one of two tools, and the backend validates the call.
 *
 * <ul>
 *   <li>{@code submit_trip_request}: needs (category + optional minutes), order, deadline.</li>
 *   <li>{@code ask_follow_up}: one question, when something essential is missing.</li>
 * </ul>
 * The model never sees store names, walking times or hours. Choosing stores and computing times is the
 * solver's job, so the model cannot invent a store or get a time wrong.
 *
 * <p>If the submitted call fails validation, the error goes back as a {@code tool_result} with
 * {@code is_error=true} and the model gets one more try.
 */
public class ClaudeTripParser implements TripParser {

    private final AnthropicClient client;
    private final String model;

    public ClaudeTripParser(AnthropicClient client, String model) {
        this.client = client;
        this.model = model;
    }

    /** Shape of submit_trip_request's input, for Jackson. */
    record SubmitInput(@JsonProperty("needs") List<NeedInput> needs,
                       @JsonProperty("order") List<List<String>> order,
                       @JsonProperty("deadline") String deadline) {
    }

    record NeedInput(@JsonProperty("category") String category, @JsonProperty("dwellMin") Integer dwellMin) {
    }

    record FollowUpInput(@JsonProperty("question") String question) {
    }

    @Override
    public ParseOutcome parse(String text, LocalTime now, List<String> categories,
                              Function<ParseOutcome.Submit, Optional<String>> validator) {
        MessageCreateParams.Builder req = MessageCreateParams.builder()
                .model(model)
                .maxTokens(2048L)
                .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
                .system(systemPrompt(now, categories))
                .addTool(submitTool(categories))
                .addTool(followUpTool())
                // "auto" plus a firm instruction: newer models reject forced tool_choice (any/tool).
                .toolChoice(ToolChoiceAuto.builder().build())
                .addUserMessage(text);

        for (int attempt = 1; attempt <= 2; attempt++) {
            Message reply = client.messages().create(req.build());
            if (reply.stopReason().filter(r -> r == StopReason.REFUSAL).isPresent()) {
                return new ParseOutcome.Unsupported("Could not understand that. Try the form instead.");
            }
            Optional<ToolUseBlock> call = reply.content().stream().flatMap(b -> b.toolUse().stream()).findFirst();
            if (call.isEmpty()) {
                return new ParseOutcome.Unsupported("No shopping stops recognised. Try the form instead.");
            }
            ToolUseBlock use = call.get();
            if (use.name().equals("ask_follow_up")) {
                return new ParseOutcome.FollowUp(use._input().convert(FollowUpInput.class).question());
            }
            SubmitInput in = use._input().convert(SubmitInput.class);
            ParseOutcome.Submit submit = new ParseOutcome.Submit(
                    in.needs() == null ? List.of() : in.needs().stream()
                            .map(n -> new ParseOutcome.NeedIntent(n.category(), n.dwellMin())).toList(),
                    in.order() == null ? List.of() : in.order(),
                    in.deadline());
            Optional<String> error = validator.apply(submit);
            if (error.isEmpty()) {
                return submit;
            }
            // Show the model what was wrong and let it correct itself once.
            req.addMessage(reply).addUserMessageOfContentBlockParams(List.of(ContentBlockParam.ofToolResult(
                    ToolResultBlockParam.builder().toolUseId(use.id()).isError(true).content(error.get()).build())));
        }
        return new ParseOutcome.Unsupported("Could not turn that into a valid trip. Try the form instead.");
    }

    private static String systemPrompt(LocalTime now, List<String> categories) {
        return """
                You turn one sentence from a shopper in a shopping mall into a trip request.
                Always answer by calling exactly one tool, never with plain text.
                The current time is %s. Store categories in this mall: %s.
                Map what the shopper wants to these categories (headphones, phones, laptops -> electronics;
                eating, dinner, coffee -> food). Never invent a category; leave out wishes that fit none.
                If they say when they must leave, call submit_trip_request with deadline as HH:mm (24-hour).
                "In 25 minutes" means now + 25 minutes. If no leaving time is given, call ask_follow_up
                and ask when they need to leave. If nothing fits any category, call ask_follow_up and say so.
                Put a group order only when the shopper says one thing comes before another.
                Each category appears at most once. At most 4 needs.
                """.formatted(now, String.join(", ", categories));
    }

    private static Tool submitTool(List<String> categories) {
        return Tool.builder()
                .name("submit_trip_request")
                .description("Submit the shopper's trip: what to do, in which order, and when to leave.")
                .inputSchema(Tool.InputSchema.builder()
                        .properties(Tool.InputSchema.Properties.builder()
                                .putAdditionalProperty("needs", JsonValue.from(Map.of(
                                        "type", "array", "maxItems", 4,
                                        "items", Map.of("type", "object",
                                                "properties", Map.of(
                                                        "category", Map.of("type", "string", "enum", categories),
                                                        "dwellMin", Map.of("type", "integer",
                                                                "description", "minutes inside, only if the shopper said")),
                                                "required", List.of("category")))))
                                .putAdditionalProperty("order", JsonValue.from(Map.of(
                                        "type", "array",
                                        "description", "chains of categories, earlier first, e.g. [[\"electronics\",\"food\"]]",
                                        "items", Map.of("type", "array", "items", Map.of("type", "string")))))
                                .putAdditionalProperty("deadline", JsonValue.from(Map.of(
                                        "type", "string", "description", "HH:mm, when the shopper leaves the mall")))
                                .build())
                        .required(List.of("needs", "deadline"))
                        .build())
                .build();
    }

    private static Tool followUpTool() {
        return Tool.builder()
                .name("ask_follow_up")
                .description("Ask the shopper one short question when the leaving time or the wishes are missing.")
                .inputSchema(Tool.InputSchema.builder()
                        .properties(Tool.InputSchema.Properties.builder()
                                .putAdditionalProperty("question", JsonValue.from(Map.of("type", "string")))
                                .build())
                        .required(List.of("question"))
                        .build())
                .build();
    }
}
