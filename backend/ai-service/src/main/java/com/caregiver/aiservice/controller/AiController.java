package com.caregiver.aiservice.controller;

import com.caregiver.aiservice.dto.CareLogAnswerResponse;
import com.caregiver.aiservice.dto.CareLogQuestionRequest;
import com.caregiver.aiservice.dto.CareLogSuggestionsResponse;
import com.caregiver.aiservice.dto.ShiftSuggestionsRequest;
import com.caregiver.aiservice.dto.ShiftSuggestionsResponse;
import com.caregiver.aiservice.dto.UserHeaders;
import com.caregiver.aiservice.service.CareLogAiService;
import com.caregiver.aiservice.service.ShiftSuggestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

// POST, not GET: every call costs money and gives a different answer, so nothing should repeat or cache it.
// Any logged-in user (X-User-Id is set by the gateway from the token).
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiController {

    private final CareLogAiService careLogAiService;
    private final ShiftSuggestionService shiftSuggestionService;

    @PostMapping("/carelog-suggestions")
    public CareLogSuggestionsResponse carelogSuggestions(
            @RequestHeader("X-User-Id") String keycloakId,
            @RequestHeader(value = "X-User-Title", required = false) String title,
            @RequestHeader(value = "X-User-Email", required = false) String email) {
        return careLogAiService.suggest(new UserHeaders(keycloakId, title, email));
    }

    @PostMapping("/carelog-question")
    public CareLogAnswerResponse carelogQuestion(
            @RequestBody CareLogQuestionRequest request,
            @RequestHeader("X-User-Id") String keycloakId,
            @RequestHeader(value = "X-User-Title", required = false) String title,
            @RequestHeader(value = "X-User-Email", required = false) String email) {
        return careLogAiService.answer(request.question(), new UserHeaders(keycloakId, title, email));
    }

    // Managers only (checked in the service)
    @PostMapping("/shift-suggestions")
    public ShiftSuggestionsResponse shiftSuggestions(
            @RequestBody ShiftSuggestionsRequest request,
            @RequestHeader("X-User-Id") String keycloakId,
            @RequestHeader(value = "X-User-Title", required = false) String title,
            @RequestHeader(value = "X-User-Email", required = false) String email) {
        return shiftSuggestionService.suggest(request.weekStart(), new UserHeaders(keycloakId, title, email));
    }
}
