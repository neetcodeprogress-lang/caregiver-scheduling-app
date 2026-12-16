package com.caregiver.aiservice.service;

import com.caregiver.aiservice.client.CareLogClient;
import com.caregiver.aiservice.client.ClaudeCareLogClient;
import com.caregiver.aiservice.dto.CareLogAnswerResponse;
import com.caregiver.aiservice.dto.CareLogEntry;
import com.caregiver.aiservice.dto.CareLogSuggestion;
import com.caregiver.aiservice.dto.CareLogSuggestionsResponse;
import com.caregiver.aiservice.dto.UserHeaders;
import com.caregiver.aiservice.exceptions.InvalidRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Claude features over everyone's care logs (they're all about the same person), limited to the last
 * {@code ai.carelog.days} days and at most {@code ai.carelog.max-logs} logs to keep each Claude call cheap.
 */
@Service
public class CareLogAiService {

    static final int MAX_QUESTION_LENGTH = 500;

    private final CareLogClient careLogClient;
    private final ClaudeCareLogClient claudeClient;
    private final int days;
    private final int maxLogs;

    public CareLogAiService(CareLogClient careLogClient,
                            ClaudeCareLogClient claudeClient,
                            @Value("${ai.carelog.days}") int days,
                            @Value("${ai.carelog.max-logs}") int maxLogs) {
        this.careLogClient = careLogClient;
        this.claudeClient = claudeClient;
        this.days = days;
        this.maxLogs = maxLogs;
    }

    public CareLogSuggestionsResponse suggest(UserHeaders user) {
        List<CareLogEntry> logs = recentLogs(user);
        if (logs.isEmpty()) {
            // Nothing to base suggestions on: don't pay for a Claude call
            return new CareLogSuggestionsResponse(List.of(), 0, days);
        }
        List<CareLogSuggestion> suggestions = claudeClient.suggestFromCareLogs(logs);
        return new CareLogSuggestionsResponse(suggestions, logs.size(), days);
    }

    public CareLogAnswerResponse answer(String question, UserHeaders user) {
        // Checked before anything else, so a bad request costs nothing
        if (question == null || question.isBlank()) {
            throw new InvalidRequestException("Type a question first.");
        }
        if (question.strip().length() > MAX_QUESTION_LENGTH) {
            throw new InvalidRequestException("Keep the question under " + MAX_QUESTION_LENGTH + " characters.");
        }
        List<CareLogEntry> logs = recentLogs(user);
        if (logs.isEmpty()) {
            return new CareLogAnswerResponse(null, 0, days);
        }
        return new CareLogAnswerResponse(claudeClient.answerQuestion(logs, question), logs.size(), days);
    }

    private List<CareLogEntry> recentLogs(UserHeaders user) {
        // carelog-service returns newest first, so this keeps the most recent ones
        return careLogClient.getRecentLogs(days, user).stream().limit(maxLogs).toList();
    }
}
