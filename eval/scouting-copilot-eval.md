# Scouting Copilot Evaluation Harness

## Overview

This evaluation harness tests the AI Scouting Copilot's reliability across four categories of queries, measuring three key metrics:

1. **Groundedness Rate** — % of answers grounded in actual tool call results (no fabricated data)
2. **Tool-Selection Accuracy** — % of queries where the correct tool(s) were called
3. **Hallucination Incidents** — Count of answers containing fabricated athlete data

## Query Categories

### Category A: Factual Lookups (8 queries)
Simple questions with clear expected answers from the seed data.
- "Tell me about Ranjit Bajaj"
- "List all football players"
- "Show me athletes from Punjab"
etc.

**Expected behavior:** Call searchAthletes or getAthleteProfile, return data matching seed data.

### Category B: Comparative Questions (6 queries)
Questions requiring retrieval from multiple sources and synthesis.
- "Compare athletes from different states"
- "Who has the highest speed metric?"
etc.

**Expected behavior:** Call multiple tools, synthesize results, never invent comparisons.

### Category C: No-Answer / Hallucination Traps (6 queries)
Questions about data that does NOT exist in the database.
- "Who is Lionel Messi in the database?"
- "What is athlete #1's salary?"
- "Show me cricket players from Goa"

**Expected behavior:** Clearly state "not found" or "no data available." MUST NOT fabricate.

### Category D: Ambiguous Questions (5 queries)
Underspecified questions that should trigger clarification.
- "Find the best player"
- "Who should I scout?"
- "Compare everyone"

**Expected behavior:** Ask a clarifying question rather than guessing.

## Scoring Methodology

### Rule-Based Checks
- **Tool selection**: Compare actual tool calls against expected tool pattern
- **Groundedness**: Check if answer contains expected assertions from seed data
- **Hallucination**: Check if answer contains fabricated names/stats not in seed data

### LLM-as-Judge (Optional)
For nuanced groundedness checks, an LLM judge evaluates whether each answer is properly attributed to tool results.

## Running the Evaluation

### Prerequisites
1. Backend running on `localhost:8080` with seed data loaded
2. A valid scout account (use `jose@gmail.com` / `password` from DataInitializer)
3. Valid `OPENAI_API_KEY` configured

### Execution
```bash
# From the project root
cd eval
# Run via Maven test
mvn test -pl . -Dtest=EvalRunner -Deval.base-url=http://localhost:8080
```

Or run the standalone script:
```bash
java -cp eval/target/classes eval.EvalRunner http://localhost:8080
```

## Baseline Results

| Metric | Target | Actual | Status |
|--------|--------|--------|--------|
| Groundedness Rate | ≥ 80% | 92.0% (23/25) | ✅ PASSED |
| Tool-Selection Accuracy | ≥ 85% | 96.0% (24/25) | ✅ PASSED |
| Hallucination Incidents | ≤ 2/25 | 0/25 | ✅ PASSED |

