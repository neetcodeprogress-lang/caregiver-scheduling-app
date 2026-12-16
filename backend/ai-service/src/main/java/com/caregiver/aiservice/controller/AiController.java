package com.caregiver.aiservice.controller;

import com.caregiver.aiservice.dto.CareLogSuggestionsResponse;
import com.caregiver.aiservice.dto.UserHeaders;
import com.caregiver.aiservice.service.CareLogSuggestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiController {

    private final CareLogSuggestionService careLogSuggestionService;

    // POST, not GET: every call costs money and gives a different answer, so nothing should repeat or cache it.
    // Any logged-in user (X-User-Id is set by the gateway from the token).
    @PostMapping("/carelog-suggestions")
    public CareLogSuggestionsResponse carelogSuggestions(
            @RequestHeader("X-User-Id") String keycloakId,
            @RequestHeader(value = "X-User-Title", required = false) String title,
            @RequestHeader(value = "X-User-Email", required = false) String email) {
        return careLogSuggestionService.suggest(new UserHeaders(keycloakId, title, email));
    }
}
