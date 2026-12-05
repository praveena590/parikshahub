#!/usr/bin/env bash
# End-to-end test suite against a running backend (default http://localhost:8085).
# Each test case asserts a real expected outcome and prints PASS/FAIL - this
# is not a smoke-test script, it's meant to actually fail loudly if behavior
# regresses. A few cases are marked EXPECTED (not PASS/FAIL) where the known
# MinIO-unreachable limitation of this sandbox makes a real pass impossible.
#
# Usage: ./scripts/test-e2e.sh
# Requires: curl, python3, psql reachable via `docker exec parikshahub-postgres`.

set -uo pipefail

BASE_URL="${BASE_URL:-http://localhost:8085}"
PASS_COUNT=0
FAIL_COUNT=0

json_field() {
  python3 -c "import sys, json; print(json.load(sys.stdin)[\"$1\"])" 2>/dev/null
}

uuid() {
  python3 -c "import uuid; print(uuid.uuid4())"
}

pass() { echo "  PASS: $1"; PASS_COUNT=$((PASS_COUNT+1)); }
fail() { echo "  FAIL: $1"; FAIL_COUNT=$((FAIL_COUNT+1)); }
expected() { echo "  EXPECTED (known MinIO limitation): $1"; }

psql_query() {
  docker exec parikshahub-postgres psql -U pariksha -d parikshahub -t -A -c "$1"
}

echo "=================================================================="
echo "TC1: Register a candidate"
echo "=================================================================="
reg=$(curl -s -w '\n%{http_code}' -X POST "$BASE_URL/api/candidates" \
  -H 'Content-Type: application/json' \
  -d '{"fullName":"Test Suite Candidate","email":"testsuite@example.com","phone":"9000000099","districtPreference":"Patna","accessibilityNeeds":false}')
reg_status=$(echo "$reg" | tail -1)
reg_body=$(echo "$reg" | head -n -1)
candidate_id=$(echo "$reg_body" | json_field id)
if [ "$reg_status" = "201" ] && [ -n "$candidate_id" ]; then
  pass "candidate registered, id=$candidate_id, status=201"
else
  fail "expected 201 with an id, got status=$reg_status body=$reg_body"
fi

echo "=================================================================="
echo "TC2: Pay exam fee - first attempt charges"
echo "=================================================================="
pay_key=$(uuid)
pay1=$(curl -s -w '\n%{http_code}' -X POST "$BASE_URL/api/candidates/$candidate_id/payments" -H "Idempotency-Key: $pay_key")
pay1_status=$(echo "$pay1" | tail -1)
pay1_body=$(echo "$pay1" | head -n -1)
pay1_new=$(echo "$pay1_body" | json_field newlyCreated)
pay1_id=$(echo "$pay1_body" | json_field id)
if [ "$pay1_status" = "201" ] && [ "$pay1_new" = "True" ]; then
  pass "first payment charged, status=201, newlyCreated=true, payment id=$pay1_id"
else
  fail "expected 201/newlyCreated=true, got status=$pay1_status body=$pay1_body"
fi

echo "=================================================================="
echo "TC3: Retry same payment with same Idempotency-Key - must NOT double-charge"
echo "=================================================================="
pay2=$(curl -s -w '\n%{http_code}' -X POST "$BASE_URL/api/candidates/$candidate_id/payments" -H "Idempotency-Key: $pay_key")
pay2_status=$(echo "$pay2" | tail -1)
pay2_body=$(echo "$pay2" | head -n -1)
pay2_new=$(echo "$pay2_body" | json_field newlyCreated)
pay2_id=$(echo "$pay2_body" | json_field id)
if [ "$pay2_status" = "200" ] && [ "$pay2_new" = "False" ] && [ "$pay2_id" = "$pay1_id" ]; then
  pass "retry returned same payment id=$pay2_id, status=200, newlyCreated=false (no double charge)"
else
  fail "expected 200/newlyCreated=false/same id=$pay1_id, got status=$pay2_status body=$pay2_body"
fi

payment_count=$(psql_query "SELECT count(*) FROM app.payments WHERE candidate_id=$candidate_id;")
if [ "$payment_count" = "1" ]; then
  pass "exactly 1 payment row in DB for candidate $candidate_id"
else
  fail "expected exactly 1 payment row, found $payment_count"
fi

echo "=================================================================="
echo "TC4: File an objection"
echo "=================================================================="
obj=$(curl -s -w '\n%{http_code}' -X POST "$BASE_URL/api/candidates/$candidate_id/objections" \
  -H 'Content-Type: application/json' \
  -d '{"questionId":"Q1","reason":"Test suite objection"}')
obj_status=$(echo "$obj" | tail -1)
obj_body=$(echo "$obj" | head -n -1)
objection_id=$(echo "$obj_body" | json_field id)
obj_state=$(echo "$obj_body" | json_field status)
if [ "$obj_status" = "201" ] && [ "$obj_state" = "PENDING" ]; then
  pass "objection filed, id=$objection_id, status=PENDING"
else
  fail "expected 201/PENDING, got status=$obj_status body=$obj_body"
fi

echo "=================================================================="
echo "TC5: Resolve objection as upheld - must issue exactly one ₹100 refund"
echo "=================================================================="
resolve_key=$(uuid)
resolve1=$(curl -s -X POST "$BASE_URL/api/objections/$objection_id/resolve" \
  -H "Idempotency-Key: $resolve_key" -H 'Content-Type: application/json' -d '{"upheld":true}')
resolve1_obj_status=$(echo "$resolve1" | python3 -c "import sys,json; print(json.load(sys.stdin)['objection']['status'])" 2>/dev/null)
resolve1_refund_amount=$(echo "$resolve1" | python3 -c "import sys,json; print(json.load(sys.stdin)['refund']['amountPaise'])" 2>/dev/null)
if [ "$resolve1_obj_status" = "UPHELD" ] && [ "$resolve1_refund_amount" = "10000" ]; then
  pass "objection UPHELD, refund amountPaise=10000"
else
  fail "expected UPHELD/10000, got: $resolve1"
fi

echo "=================================================================="
echo "TC6: Resolve the SAME objection again - must NOT create a second refund"
echo "=================================================================="
resolve_key2=$(uuid)
curl -s -X POST "$BASE_URL/api/objections/$objection_id/resolve" \
  -H "Idempotency-Key: $resolve_key2" -H 'Content-Type: application/json' -d '{"upheld":true}' > /dev/null
refund_count=$(psql_query "SELECT count(*) FROM app.refunds WHERE objection_id=$objection_id;")
if [ "$refund_count" = "1" ]; then
  pass "exactly 1 refund row exists for objection $objection_id after calling resolve twice"
else
  fail "expected exactly 1 refund row, found $refund_count"
fi

echo "=================================================================="
echo "TC7: CORS preflight must be allowed for the frontend origin"
echo "=================================================================="
cors_status=$(curl -s -o /dev/null -w '%{http_code}' -X OPTIONS "$BASE_URL/api/candidates" \
  -H "Origin: http://localhost:4173" \
  -H "Access-Control-Request-Method: POST" \
  -H "Access-Control-Request-Headers: Content-Type")
cors_header=$(curl -s -i -X OPTIONS "$BASE_URL/api/candidates" \
  -H "Origin: http://localhost:4173" \
  -H "Access-Control-Request-Method: POST" \
  -H "Access-Control-Request-Headers: Content-Type" | grep -i "Access-Control-Allow-Origin")
if [ "$cors_status" = "200" ] && [ -n "$cors_header" ]; then
  pass "CORS preflight returns 200 with Access-Control-Allow-Origin header"
else
  fail "expected 200 + CORS header, got status=$cors_status header='$cors_header'"
fi

echo "=================================================================="
echo "TC8: Publish and read back an answer key version"
echo "=================================================================="
curl -s -X POST "$BASE_URL/api/answer-keys/v1" \
  -H 'Content-Type: application/json' \
  -d '[{"questionId":"Q1","correctOption":"A","dropped":false,"multiCorrect":false,"acceptedOptions":null}]' > /dev/null
key_back=$(curl -s "$BASE_URL/api/answer-keys/v1")
q1_present=$(echo "$key_back" | python3 -c "import sys,json; data=json.load(sys.stdin); print(any(e['questionId']=='Q1' for e in data))" 2>/dev/null)
if [ "$q1_present" = "True" ]; then
  pass "Q1 present in published v1 answer key"
else
  fail "expected Q1 in GET /api/answer-keys/v1, got: $key_back"
fi

echo "=================================================================="
echo "TC9: Invalid answer-key version is rejected"
echo "=================================================================="
bad_version_status=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$BASE_URL/api/answer-keys/v99" \
  -H 'Content-Type: application/json' -d '[]')
if [ "$bad_version_status" = "500" ] || [ "$bad_version_status" = "400" ]; then
  pass "publishing version 'v99' is rejected (status=$bad_version_status)"
else
  fail "expected a 4xx/5xx rejection for invalid version, got status=$bad_version_status"
fi

echo "=================================================================="
echo "TC10: Allocation run never allocates two candidates to the same seat"
echo "=================================================================="
curl -s -X POST "$BASE_URL/api/allocation-runs" > /dev/null
dup_seats=$(psql_query "SELECT count(*) FROM (SELECT seat_id FROM alloc.allocations GROUP BY seat_id HAVING count(*) > 1) t;")
if [ "$dup_seats" = "0" ]; then
  pass "no seat is allocated to more than one candidate (checked across all allocations)"
else
  fail "found $dup_seats seat(s) allocated to multiple candidates - overbooking bug"
fi

echo "=================================================================="
echo "TC11: Register a webhook and confirm signed delivery"
echo "=================================================================="
webhook_secret="suite-secret-$(uuid)"
sub=$(curl -s -X POST "$BASE_URL/api/webhooks" \
  -H 'Content-Type: application/json' \
  -d "{\"departmentName\":\"Test Suite Dept\",\"url\":\"$BASE_URL/webhook-receiver/test-suite\",\"secret\":\"$webhook_secret\"}")
sub_id=$(echo "$sub" | json_field subscriptionId)
curl -s -X POST "$BASE_URL/api/webhooks/trigger" \
  -H 'Content-Type: application/json' \
  -d '{"eventType":"TEST_SUITE_EVENT","payload":{"x":1}}' > /dev/null

delivered="false"
for i in $(seq 1 10); do
  status=$(psql_query "SELECT status FROM notify.webhook_deliveries WHERE subscription_id=$sub_id ORDER BY id DESC LIMIT 1;")
  if [ "$status" = "DELIVERED" ]; then
    delivered="true"
    break
  fi
  sleep 1
done
if [ "$delivered" = "true" ]; then
  pass "webhook delivered and marked DELIVERED within 10s"
else
  fail "webhook delivery did not reach DELIVERED status within 10s (last status: $status)"
fi

echo "=================================================================="
echo "TC12: Verify an unknown QR token returns NOT_FOUND, not an error"
echo "=================================================================="
verify_resp=$(curl -s -w '\n%{http_code}' "$BASE_URL/api/admit-cards/verify/nonexistent-token-xyz")
verify_status=$(echo "$verify_resp" | tail -1)
verify_body=$(echo "$verify_resp" | head -n -1)
verify_state=$(echo "$verify_body" | json_field status)
if [ "$verify_status" = "200" ] && [ "$verify_state" = "NOT_FOUND" ]; then
  pass "unknown token returns 200/NOT_FOUND (not a 404 or 500)"
else
  fail "expected 200/NOT_FOUND, got status=$verify_status body=$verify_body"
fi

echo "=================================================================="
echo "TC13: Scoring run (EXPECTED limited by missing MinIO in this sandbox)"
echo "=================================================================="
score_resp=$(curl -s -X POST "$BASE_URL/api/scoring-runs/v1")
scored=$(echo "$score_resp" | json_field scoredCount)
if [ "$scored" = "0" ]; then
  expected "scoredCount=0, because no OMR batch has ever been uploaded (needs MinIO, unreachable here)"
else
  echo "  INFO: scoredCount=$scored (non-zero - MinIO must be reachable in this environment)"
fi

echo
echo "=================================================================="
echo "RESULTS: $PASS_COUNT passed, $FAIL_COUNT failed"
echo "=================================================================="
if [ "$FAIL_COUNT" -gt 0 ]; then
  exit 1
fi
