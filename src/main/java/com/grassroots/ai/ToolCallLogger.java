package com.grassroots.ai;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Thread-safe per-request logger that collects tool call records
 * during a copilot query execution. Each copilot request gets its own
 * ToolCallLogger instance to track which tools were called, with what
 * arguments, and how long each call took.
 */
public class ToolCallLogger {

    private final List<ToolCallRecord> records = Collections.synchronizedList(new ArrayList<>());

    public void log(String toolName, String arguments, String resultSummary, long durationMs) {
        records.add(ToolCallRecord.builder()
                .toolName(toolName)
                .arguments(arguments)
                .resultSummary(resultSummary)
                .durationMs(durationMs)
                .build());
    }

    public List<ToolCallRecord> getRecords() {
        return Collections.unmodifiableList(new ArrayList<>(records));
    }

    public void clear() {
        records.clear();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ToolCallRecord {
        private String toolName;
        private String arguments;
        private String resultSummary;
        private long durationMs;
    }
}
