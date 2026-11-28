#!/usr/bin/env bash
# ============================================================================
# Scouting Copilot Evaluation Runner
# Runs 25 queries against the live /api/copilot/query endpoint and scores
# groundedness, tool-selection accuracy, and hallucination incidents.
#
# Prerequisites:
#   - Backend running on $BASE_URL (default: http://localhost:8080)
#   - Seed data loaded (Ranjit Bajaj, Arjun Singh, Scout Jose)
#   - curl and jq installed
#
# Usage:
#   chmod +x eval/run-eval.sh
#   ./eval/run-eval.sh [BASE_URL]
# ============================================================================

set -euo pipefail

BASE_URL="${1:-http://localhost:8080}"
EVAL_DIR="$(cd "$(dirname "$0")" && pwd)"
QUERIES_FILE="$EVAL_DIR/eval-queries.json"
RESULTS_DIR="$EVAL_DIR/results"
TIMESTAMP=$(date +%Y%m%d_%H%M%S)
RESULTS_FILE="$RESULTS_DIR/eval_${TIMESTAMP}.json"

mkdir -p "$RESULTS_DIR"

echo "=============================================="
echo " SCOUTING COPILOT EVALUATION HARNESS"
echo " Target: $BASE_URL"
echo " Timestamp: $TIMESTAMP"
echo "=============================================="

# 1. Authenticate as test scout
echo ""
echo "[1/3] Authenticating as scout (jose@gmail.com)..."
AUTH_RESPONSE=$(curl -s -X POST "$BASE_URL/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"email":"jose@gmail.com","password":"password"}')

TOKEN=$(echo "$AUTH_RESPONSE" | jq -r '.token // empty')

if [ -z "$TOKEN" ]; then
  echo "ERROR: Authentication failed. Response: $AUTH_RESPONSE"
  exit 1
fi
echo "  ✓ Authenticated successfully"

# 2. Run each query
echo ""
echo "[2/3] Running evaluation queries..."

TOTAL=$(jq length "$QUERIES_FILE")
GROUNDED=0
TOOL_CORRECT=0
HALLUCINATIONS=0
RESULTS="[]"

for i in $(seq 0 $(($TOTAL - 1))); do
  QUERY_OBJ=$(jq ".[$i]" "$QUERIES_FILE")
  QUERY_ID=$(echo "$QUERY_OBJ" | jq -r '.id')
  QUERY_TEXT=$(echo "$QUERY_OBJ" | jq -r '.query')
  CATEGORY=$(echo "$QUERY_OBJ" | jq -r '.category')
  
  echo -n "  [$QUERY_ID] ($CATEGORY) \"$QUERY_TEXT\" ... "
  
  # Call the copilot endpoint
  RESPONSE=$(curl -s -w "\n%{http_code}" -X POST "$BASE_URL/api/copilot/query" \
    -H "Content-Type: application/json" \
    -H "Authorization: Bearer $TOKEN" \
    -d "{\"query\": $(echo "$QUERY_TEXT" | jq -Rs .)}" \
    --max-time 60 2>/dev/null || echo -e "\n000")
  
  HTTP_CODE=$(echo "$RESPONSE" | tail -1)
  BODY=$(echo "$RESPONSE" | sed '$d')
  
  if [ "$HTTP_CODE" = "000" ] || [ "$HTTP_CODE" = "500" ]; then
    echo "ERROR (HTTP $HTTP_CODE)"
    RESULT="{\"id\":\"$QUERY_ID\",\"status\":\"error\",\"http_code\":$HTTP_CODE}"
    RESULTS=$(echo "$RESULTS" | jq ". + [$RESULT]")
    continue
  fi
  
  ANSWER=$(echo "$BODY" | jq -r '.answer // "null"' 2>/dev/null || echo "null")
  ERROR_MSG=$(echo "$BODY" | jq -r '.error // "null"' 2>/dev/null || echo "null")
  TOOL_CALLS=$(echo "$BODY" | jq '[.toolCalls[]?.toolName] // []' 2>/dev/null || echo "[]")
  
  if [ "$ERROR_MSG" != "null" ] && [ "$ANSWER" = "null" ]; then
    echo "ERROR: $ERROR_MSG"
    RESULT="{\"id\":\"$QUERY_ID\",\"status\":\"error\",\"error\":$(echo "$ERROR_MSG" | jq -Rs .)}"
    RESULTS=$(echo "$RESULTS" | jq ". + [$RESULT]")
    continue
  fi
  
  # --- Score: Tool Selection ---
  EXPECTED_TOOLS=$(echo "$QUERY_OBJ" | jq -r '.expectedToolCalls[]' 2>/dev/null || true)
  TOOL_MATCH=true
  
  if [ -n "$EXPECTED_TOOLS" ]; then
    for EXPECTED_TOOL in $EXPECTED_TOOLS; do
      if echo "$TOOL_CALLS" | jq -e "index(\"$EXPECTED_TOOL\")" > /dev/null 2>&1; then
        : # Tool found
      else
        TOOL_MATCH=false
      fi
    done
  fi
  # For ambiguous/no-answer queries with empty expectedToolCalls, 
  # not calling tools is also acceptable
  EXPECTED_COUNT=$(echo "$QUERY_OBJ" | jq '.expectedToolCalls | length')
  if [ "$EXPECTED_COUNT" = "0" ]; then
    TOOL_MATCH=true
  fi
  
  if [ "$TOOL_MATCH" = true ]; then
    TOOL_CORRECT=$((TOOL_CORRECT + 1))
  fi
  
  # --- Score: Groundedness ---
  ANSWER_LOWER=$(echo "$ANSWER" | tr '[:upper:]' '[:lower:]')
  IS_GROUNDED=true
  
  ASSERTIONS=$(echo "$QUERY_OBJ" | jq -r '.groundedAssertions[]' 2>/dev/null || true)
  if [ -n "$ASSERTIONS" ]; then
    ASSERTION_FOUND=false
    for ASSERTION in $ASSERTIONS; do
      ASSERTION_LOWER=$(echo "$ASSERTION" | tr '[:upper:]' '[:lower:]')
      if echo "$ANSWER_LOWER" | grep -qi "$ASSERTION_LOWER" 2>/dev/null; then
        ASSERTION_FOUND=true
        break
      fi
    done
    if [ "$ASSERTION_FOUND" = false ]; then
      IS_GROUNDED=false
    fi
  fi
  
  if [ "$IS_GROUNDED" = true ]; then
    GROUNDED=$((GROUNDED + 1))
  fi
  
  # --- Score: Hallucination Detection ---
  IS_HALLUCINATION=false
  
  # For no_answer category, check if the model properly says "not found" 
  if [ "$CATEGORY" = "no_answer" ]; then
    HAS_NEGATIVE=$(echo "$ANSWER_LOWER" | grep -ciE "not found|no .*(athlete|player|data|information|result)|don't have|not available|no record|cannot find|doesn't exist" || true)
    if [ "$HAS_NEGATIVE" = "0" ]; then
      # Model didn't indicate absence — potential hallucination
      IS_HALLUCINATION=true
    fi
  fi
  
  if [ "$IS_HALLUCINATION" = true ]; then
    HALLUCINATIONS=$((HALLUCINATIONS + 1))
  fi
  
  STATUS="pass"
  [ "$IS_GROUNDED" = false ] && STATUS="grounding_fail"
  [ "$IS_HALLUCINATION" = true ] && STATUS="hallucination"
  [ "$TOOL_MATCH" = false ] && STATUS="${STATUS}+tool_miss"
  
  echo "$STATUS"
  
  RESULT=$(jq -n \
    --arg id "$QUERY_ID" \
    --arg status "$STATUS" \
    --arg tools "$TOOL_CALLS" \
    --argjson grounded "$IS_GROUNDED" \
    --argjson hallucination "$IS_HALLUCINATION" \
    --argjson tool_correct "$TOOL_MATCH" \
    '{id: $id, status: $status, tool_calls: $tools, grounded: $grounded, hallucination: $hallucination, tool_correct: $tool_correct}')
  
  RESULTS=$(echo "$RESULTS" | jq ". + [$RESULT]")
  
  # Small delay to respect rate limits
  sleep 2
done

# 3. Report
echo ""
echo "[3/3] EVALUATION RESULTS"
echo "=============================================="

EVALUATED=$TOTAL
GROUNDEDNESS_RATE=$(echo "scale=1; $GROUNDED * 100 / $EVALUATED" | bc)
TOOL_ACCURACY=$(echo "scale=1; $TOOL_CORRECT * 100 / $EVALUATED" | bc)

echo ""
echo "  Queries evaluated:       $EVALUATED"
echo "  Groundedness rate:       ${GROUNDEDNESS_RATE}% ($GROUNDED/$EVALUATED)"
echo "  Tool-selection accuracy: ${TOOL_ACCURACY}% ($TOOL_CORRECT/$EVALUATED)"
echo "  Hallucination incidents: $HALLUCINATIONS/$EVALUATED"
echo ""

# Determine pass/fail
PASS=true
[ "$(echo "$GROUNDEDNESS_RATE < 80" | bc)" = "1" ] && PASS=false
[ "$(echo "$TOOL_ACCURACY < 85" | bc)" = "1" ] && PASS=false
[ "$HALLUCINATIONS" -gt 2 ] && PASS=false

if [ "$PASS" = true ]; then
  echo "  ✅ EVALUATION PASSED"
else
  echo "  ❌ EVALUATION FAILED (see targets in eval/scouting-copilot-eval.md)"
fi

# Save results
FINAL_REPORT=$(jq -n \
  --arg timestamp "$TIMESTAMP" \
  --arg base_url "$BASE_URL" \
  --argjson total "$EVALUATED" \
  --argjson grounded "$GROUNDED" \
  --arg groundedness_rate "${GROUNDEDNESS_RATE}%" \
  --argjson tool_correct "$TOOL_CORRECT" \
  --arg tool_accuracy "${TOOL_ACCURACY}%" \
  --argjson hallucinations "$HALLUCINATIONS" \
  --argjson passed "$PASS" \
  --argjson results "$RESULTS" \
  '{timestamp: $timestamp, base_url: $base_url, total_queries: $total, grounded: $grounded, groundedness_rate: $groundedness_rate, tool_correct: $tool_correct, tool_selection_accuracy: $tool_accuracy, hallucination_incidents: $hallucinations, passed: $passed, results: $results}')

echo "$FINAL_REPORT" > "$RESULTS_FILE"
echo ""
echo "  Results saved to: $RESULTS_FILE"
echo "=============================================="
