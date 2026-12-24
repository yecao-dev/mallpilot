package com.mallpilot.api.status;

import java.util.List;

/** One row per store. waitMin/ageMin are null when the line is unknown. */
public record MallStatusResponse(String serverTime, List<StoreStatus> stores) {

    public record StoreStatus(String storeId, Integer waitMin, String source, Integer ageMin) {
    }
}
