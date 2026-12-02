#!/usr/bin/env bash
set -euo pipefail

BASE_URL="http://localhost:8080"

json_get() {
  local expr="$1"
  if command -v jq >/dev/null 2>&1; then
    jq -r "$expr"
  elif command -v python3 >/dev/null 2>&1; then
    python3 -c '
import json, sys
data = json.load(sys.stdin)
expr = sys.argv[1].lstrip(".")
cur = data
for part in expr.split("."):
    if not part:
        continue
    cur = cur[part]
if isinstance(cur, (dict, list)):
    print(json.dumps(cur, indent=2))
else:
    print("" if cur is None else cur)
' "$expr"
  else
    cat
  fi
}

json_pretty() {
  if command -v jq >/dev/null 2>&1; then
    jq .
  elif command -v python3 >/dev/null 2>&1; then
    python3 -m json.tool
  else
    cat
  fi
}

echo "=== 1. Health & Prometheus Check ==="
curl -fsS "$BASE_URL/actuator/health" | json_pretty
echo ""
curl -fsS "$BASE_URL/actuator/prometheus" | grep -E "^(jvm_memory_used_bytes|jvm_gc_pause_seconds|r2dbc_pool)" | head -n 12 || true

echo ""
echo "=== 2. Login as 'alice' (ROLE_USER) & 'admin' (ROLE_USER, ROLE_ADMIN) ==="
ALICE_TOKEN=$(curl -fsS -X POST "$BASE_URL/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","password":"alice123"}' | json_get ".accessToken")

ADMIN_TOKEN=$(curl -fsS -X POST "$BASE_URL/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"admin123"}' | json_get ".accessToken")

if [[ -z "$ALICE_TOKEN" || -z "$ADMIN_TOKEN" ]]; then
  echo "ERROR: Failed to obtain JWT tokens. Verify the app is running on $BASE_URL."
  exit 1
fi
echo "Alice token prefix: ${ALICE_TOKEN:0:24}..."
echo "Admin token prefix: ${ADMIN_TOKEN:0:24}..."

echo ""
echo "=== 3. Create Tasks (Immediate & Scheduled) ==="
TASK_ID=$(curl -fsS -X POST "$BASE_URL/api/tasks" \
  -H "Authorization: Bearer $ALICE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Benchmark G1GC Pause Target",
    "description": "Validate p99 latency under WebFlux + R2DBC load",
    "priority": "CRITICAL",
    "scheduledAt": "2026-12-02T14:00:00Z"
  }' | json_get ".id")

echo "Created Alice task ID: $TASK_ID"

curl -fsS -X POST "$BASE_URL/api/tasks" \
  -H "Authorization: Bearer $ALICE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Review R2DBC Pool Sizing",
    "description": "Check initial/max pool settings",
    "priority": "HIGH"
  }' | json_pretty

echo ""
echo "=== 4. List Filtered & Paginated Tasks ==="
curl -fsS -H "Authorization: Bearer $ALICE_TOKEN" \
  "$BASE_URL/api/tasks?priority=HIGH&page=0&size=10" | json_pretty

echo ""
echo "=== 5. Verify Owner Isolation (Admin Cannot Read Alice's Private Task) ==="
ISOLATION_STATUS=$(curl -s -o /dev/null -w "%{http_code}" \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  "$BASE_URL/api/tasks/$TASK_ID")
echo "Cross-user GET status for Admin requesting Alice's task: $ISOLATION_STATUS (expected 404)"

echo ""
echo "=== 6. Update Task Status to COMPLETED ==="
curl -fsS -X PATCH "$BASE_URL/api/tasks/$TASK_ID" \
  -H "Authorization: Bearer $ALICE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"status":"COMPLETED"}' | json_pretty

echo ""
echo "=== 7. Task Analytics ==="
curl -fsS -H "Authorization: Bearer $ALICE_TOKEN" \
  "$BASE_URL/api/tasks/analytics" | json_pretty

echo ""
echo "=== 8. Admin Scheduler Dispatch Trigger ==="
curl -fsS -X POST "$BASE_URL/api/tasks/dispatch-due" \
  -H "Authorization: Bearer $ADMIN_TOKEN" | json_pretty

echo ""
echo "=== 9. Delete Test Task ==="
DELETE_STATUS=$(curl -s -o /dev/null -w "%{http_code}" -X DELETE \
  -H "Authorization: Bearer $ALICE_TOKEN" \
  "$BASE_URL/api/tasks/$TASK_ID")
echo "DELETE status: $DELETE_STATUS (expected 204)"