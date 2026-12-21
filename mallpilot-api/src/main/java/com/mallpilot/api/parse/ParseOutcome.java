package com.mallpilot.api.parse;

import java.util.List;

/** What the model decided to do with the user's sentence. Exactly one of three shapes. */
public sealed interface ParseOutcome {

    /** The model called submit_trip_request. Not trusted yet: ParseService validates it. */
    record Submit(List<NeedIntent> needs, List<List<String>> order, String deadline) implements ParseOutcome {
    }

    /** The model called ask_follow_up because something essential (usually the deadline) is missing. */
    record FollowUp(String question) implements ParseOutcome {
    }

    /** Nothing usable: no tool call, or a second invalid call. */
    record Unsupported(String message) implements ParseOutcome {
    }

    record NeedIntent(String category, Integer dwellMin) {
    }
}
