package com.caregiver.aiservice.client;

import com.anthropic.errors.AnthropicException;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.BetaUsage;
import com.caregiver.aiservice.exceptions.UnavailableException;
import lombok.extern.slf4j.Slf4j;

import java.util.Optional;

/** Small pieces shared by the classes that call Claude. */
@Slf4j
final class ClaudeSupport {

    private ClaudeSupport() {
    }

    static void requireApiKey(String apiKey) {
        if (apiKey.isBlank()) {
            throw new UnavailableException("AI features aren't set up: ANTHROPIC_API_KEY is missing.");
        }
    }

    static UnavailableException unavailable(AnthropicException e) {
        // Bad key, out of credit, rate limit, overloaded, network: the reason is in the log
        return new UnavailableException("Claude is unavailable right now. Try again in a minute.", e);
    }

    static void logUsage(String call, String model, Optional<BetaStopReason> stopReason, BetaUsage usage) {
        log.info("Claude answered ({}): model={} stop_reason={} input_tokens={} output_tokens={}", call, model,
                stopReason.map(BetaStopReason::asString).orElse("none"), usage.inputTokens(), usage.outputTokens());
    }

    static boolean isRefusal(Optional<BetaStopReason> stopReason) {
        return stopReason.filter(BetaStopReason.REFUSAL::equals).isPresent();
    }
}
