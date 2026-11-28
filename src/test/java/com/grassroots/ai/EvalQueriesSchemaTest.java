package com.grassroots.ai;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class EvalQueriesSchemaTest {

    @Test
    void testEvalQueriesStructureAndCategories() throws IOException {
        File queriesFile = new File("eval/eval-queries.json");
        assertTrue(queriesFile.exists(), "eval/eval-queries.json should exist");

        ObjectMapper mapper = new ObjectMapper();
        List<Map<String, Object>> queries = mapper.readValue(queriesFile, new TypeReference<>() {});

        assertTrue(queries.size() >= 20, "Should have at least 20 evaluation queries, found " + queries.size());

        Set<String> categories = queries.stream()
                .map(q -> (String) q.get("category"))
                .collect(Collectors.toSet());

        // Must cover all 4 mandatory categories
        assertTrue(categories.contains("factual"), "Must include factual queries");
        assertTrue(categories.contains("comparative"), "Must include comparative queries");
        assertTrue(categories.contains("no_answer"), "Must include no_answer / hallucination trap queries");
        assertTrue(categories.contains("ambiguous"), "Must include ambiguous queries");

        for (Map<String, Object> q : queries) {
            assertNotNull(q.get("id"), "Query must have an ID");
            assertNotNull(q.get("query"), "Query must have query text");
            assertNotNull(q.get("category"), "Query must have category");
            assertNotNull(q.get("expectedToolCalls"), "Query must specify expectedToolCalls");
        }
    }
}
