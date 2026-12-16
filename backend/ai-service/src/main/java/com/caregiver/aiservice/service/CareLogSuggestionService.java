package com.caregiver.aiservice.service;

import com.caregiver.aiservice.client.CareLogClient;
import com.caregiver.aiservice.client.ClaudeSuggestionClient;
import com.caregiver.aiservice.dto.CareLogEntry;
import com.caregiver.aiservice.dto.CareLogSuggestion;
import com.caregiver.aiservice.dto.CareLogSuggestionsResponse;
import com.caregiver.aiservice.dto.UserHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Suggestions from everyone's care logs (they're all about the same person), limited to the last
 * {@code ai.carelog.days} days and at most {@code ai.carelog.max-logs} logs to keep each Claude call cheap.
 */
@Service
public class CareLogSuggestionService {

    private final CareLogClient careLogClient;
    private final ClaudeSuggestionClient claudeClient;
    private final int days;
    private final int maxLogs;

    public CareLogSuggestionService(CareLogClient careLogClient,
                                    ClaudeSuggestionClient claudeClient,
                                    @Value("${ai.carelog.days}") int days,
                                    @Value("${ai.carelog.max-logs}") int maxLogs) {
        this.careLogClient = careLogClient;
        this.claudeClient = claudeClient;
        this.days = days;
        this.maxLogs = maxLogs;
    }

    public CareLogSuggestionsResponse suggest(UserHeaders user) {
        // carelog-service returns newest first, so this keeps the most recent ones
        List<CareLogEntry> logs = careLogClient.getRecentLogs(days, user).stream().limit(maxLogs).toList();
        if (logs.isEmpty()) {
            // Nothing to base suggestions on: don't pay for a Claude call
            return new CareLogSuggestionsResponse(List.of(), 0, days);
        }
        List<CareLogSuggestion> suggestions = claudeClient.suggestFromCareLogs(logs);
        return new CareLogSuggestionsResponse(suggestions, logs.size(), days);
    }
}
