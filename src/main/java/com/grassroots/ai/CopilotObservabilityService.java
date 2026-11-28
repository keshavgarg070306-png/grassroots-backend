package com.grassroots.ai;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * Observability service for AI Scouting Copilot.
 * Records OpenTelemetry-compatible metrics for request latency,
 * LLM duration, tool call duration, token counts, and cost estimation.
 */
@Service
@Slf4j
public class CopilotObservabilityService {

    private final MeterRegistry meterRegistry;
    private final Timer queryTotalTimer;
    private final Timer llmCallTimer;
    private final Counter promptTokensCounter;
    private final Counter completionTokensCounter;
    private final Counter querySuccessCounter;
    private final Counter queryErrorCounter;

    @Autowired
    public CopilotObservabilityService(@Autowired(required = false) MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        if (meterRegistry != null) {
            this.queryTotalTimer = Timer.builder("copilot.query.total.duration")
                    .description("Total duration of AI copilot queries")
                    .register(meterRegistry);
            this.llmCallTimer = Timer.builder("copilot.llm.call.duration")
                    .description("Duration of raw LLM calls")
                    .register(meterRegistry);
            this.promptTokensCounter = Counter.builder("copilot.tokens.prompt")
                    .description("Count of prompt tokens consumed")
                    .register(meterRegistry);
            this.completionTokensCounter = Counter.builder("copilot.tokens.completion")
                    .description("Count of completion tokens generated")
                    .register(meterRegistry);
            this.querySuccessCounter = Counter.builder("copilot.query.success")
                    .description("Count of successful copilot queries")
                    .register(meterRegistry);
            this.queryErrorCounter = Counter.builder("copilot.query.error")
                    .description("Count of failed copilot queries")
                    .register(meterRegistry);
        } else {
            this.queryTotalTimer = null;
            this.llmCallTimer = null;
            this.promptTokensCounter = null;
            this.completionTokensCounter = null;
            this.querySuccessCounter = null;
            this.queryErrorCounter = null;
        }
    }

    public void recordQueryDuration(long durationMs) {
        if (queryTotalTimer != null) {
            queryTotalTimer.record(durationMs, TimeUnit.MILLISECONDS);
        }
    }

    public void recordLlmDuration(long durationMs) {
        if (llmCallTimer != null) {
            llmCallTimer.record(durationMs, TimeUnit.MILLISECONDS);
        }
    }

    public void recordToolCallDuration(String toolName, long durationMs) {
        if (meterRegistry != null) {
            Timer.builder("copilot.tool.duration")
                    .tag("tool", toolName)
                    .description("Duration of individual tool calls")
                    .register(meterRegistry)
                    .record(durationMs, TimeUnit.MILLISECONDS);
        }
    }

    public void recordTokens(long promptTokens, long completionTokens) {
        if (promptTokensCounter != null) {
            promptTokensCounter.increment(promptTokens);
        }
        if (completionTokensCounter != null) {
            completionTokensCounter.increment(completionTokens);
        }
    }

    public void recordSuccess() {
        if (querySuccessCounter != null) {
            querySuccessCounter.increment();
        }
    }

    public void recordError(String errorType) {
        if (queryErrorCounter != null) {
            queryErrorCounter.increment();
        }
        if (meterRegistry != null) {
            Counter.builder("copilot.query.errors")
                    .tag("type", errorType)
                    .register(meterRegistry)
                    .increment();
        }
    }
}
