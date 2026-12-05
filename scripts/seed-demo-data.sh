#!/usr/bin/env bash
# Seeds the running backend (http://localhost:8085 by default) with
# realistic demo data by calling the real API - not raw SQL inserts - so the
# seeded data goes through actual idempotency/event/allocation logic.
#
# Usage: ./scripts/seed-demo-data.sh
# Requires: curl, python3 (for JSON parsing and UUID generation).

set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8085}"

json_field() {
  python3 -c "import sys, json; print(json.load(sys.stdin)[\"$1\"])"
}

uuid() {
  python3 -c "import uuid; print(uuid.uuid4())"
}

echo "== Registering candidates =="
declare -a CANDIDATE_IDS=()
declare -a DISTRICTS=("Patna" "Gaya" "Bhagalpur" "Muzaffarpur")
NAMES=("Asha Kumari" "Ravi Kumar" "Priya Singh" "Amit Verma" "Sunita Devi" "Vikram Yadav" "Neha Gupta" "Suresh Prasad" "Kavita Sharma" "Manoj Tiwari" "Pooja Rani" "Deepak Mishra")

i=0
for name in "${NAMES[@]}"; do
  district="${DISTRICTS[$((i % 4))]}"
  accessible="false"
  if (( i % 5 == 0 )); then accessible="true"; fi
  email="candidate$((i+1))@example.com"
  phone="90000000$(printf '%02d' $((i+1)))"

  response=$(curl -s -X POST "$BASE_URL/api/candidates" \
    -H 'Content-Type: application/json' \
    -d "{\"fullName\":\"$name\",\"email\":\"$email\",\"phone\":\"$phone\",\"districtPreference\":\"$district\",\"accessibilityNeeds\":$accessible}")
  id=$(echo "$response" | json_field id)
  CANDIDATE_IDS+=("$id")
  echo "  candidate #$id: $name ($district, accessible=$accessible)"
  i=$((i+1))
done

echo "== Paying exam fees (idempotent) =="
for id in "${CANDIDATE_IDS[@]}"; do
  key=$(uuid)
  curl -s -X POST "$BASE_URL/api/candidates/$id/payments" -H "Idempotency-Key: $key" > /dev/null
  echo "  candidate #$id paid"
done

echo "== Filing a few objections =="
obj1=$(curl -s -X POST "$BASE_URL/api/candidates/${CANDIDATE_IDS[0]}/objections" \
  -H 'Content-Type: application/json' \
  -d '{"questionId":"Q3","reason":"Question has no correct option among the choices given"}')
obj1_id=$(echo "$obj1" | json_field id)
echo "  objection #$obj1_id filed by candidate #${CANDIDATE_IDS[0]}"

obj2=$(curl -s -X POST "$BASE_URL/api/candidates/${CANDIDATE_IDS[1]}/objections" \
  -H 'Content-Type: application/json' \
  -d '{"questionId":"Q7","reason":"Diagram in question is unclear/misprinted"}')
obj2_id=$(echo "$obj2" | json_field id)
echo "  objection #$obj2_id filed by candidate #${CANDIDATE_IDS[1]}"

echo "== Resolving objections =="
key=$(uuid)
curl -s -X POST "$BASE_URL/api/objections/$obj1_id/resolve" \
  -H "Idempotency-Key: $key" -H 'Content-Type: application/json' \
  -d '{"upheld":true}' > /dev/null
echo "  objection #$obj1_id upheld (refund issued)"

key=$(uuid)
curl -s -X POST "$BASE_URL/api/objections/$obj2_id/resolve" \
  -H "Idempotency-Key: $key" -H 'Content-Type: application/json' \
  -d '{"upheld":false}' > /dev/null
echo "  objection #$obj2_id rejected"

echo "== Publishing answer key v1 (10 questions, one dropped, one multi-correct) =="
curl -s -X POST "$BASE_URL/api/answer-keys/v1" \
  -H 'Content-Type: application/json' \
  -d '[
    {"questionId":"Q1","correctOption":"A","dropped":false,"multiCorrect":false,"acceptedOptions":null},
    {"questionId":"Q2","correctOption":"B","dropped":false,"multiCorrect":false,"acceptedOptions":null},
    {"questionId":"Q3","correctOption":"C","dropped":true,"multiCorrect":false,"acceptedOptions":null},
    {"questionId":"Q4","correctOption":"D","dropped":false,"multiCorrect":false,"acceptedOptions":null},
    {"questionId":"Q5","correctOption":"A","dropped":false,"multiCorrect":true,"acceptedOptions":"A,C"},
    {"questionId":"Q6","correctOption":"B","dropped":false,"multiCorrect":false,"acceptedOptions":null},
    {"questionId":"Q7","correctOption":"C","dropped":false,"multiCorrect":false,"acceptedOptions":null},
    {"questionId":"Q8","correctOption":"D","dropped":false,"multiCorrect":false,"acceptedOptions":null},
    {"questionId":"Q9","correctOption":"A","dropped":false,"multiCorrect":false,"acceptedOptions":null},
    {"questionId":"Q10","correctOption":"B","dropped":false,"multiCorrect":false,"acceptedOptions":null}
  ]' > /dev/null
echo "  answer key v1 published"

echo "== Running the allocation algorithm =="
alloc_result=$(curl -s -X POST "$BASE_URL/api/allocation-runs")
echo "  $alloc_result"

echo "== Registering department webhooks =="
w1=$(curl -s -X POST "$BASE_URL/api/webhooks" \
  -H 'Content-Type: application/json' \
  -d '{"departmentName":"Home Department","url":"http://localhost:8085/webhook-receiver/home-department","secret":"home-secret"}')
echo "  $w1"

w2=$(curl -s -X POST "$BASE_URL/api/webhooks" \
  -H 'Content-Type: application/json' \
  -d '{"departmentName":"Education Department","url":"http://localhost:8085/webhook-receiver/education-department","secret":"edu-secret"}')
echo "  $w2"

echo "== Triggering a test webhook delivery to all departments =="
curl -s -X POST "$BASE_URL/api/webhooks/trigger" \
  -H 'Content-Type: application/json' \
  -d '{"eventType":"RESULTS_PUBLISHED","payload":{"announcement":"Demo results are now available"}}' > /dev/null
echo "  triggered"

echo
echo "Done. Seeded ${#CANDIDATE_IDS[@]} candidates across Patna/Gaya/Bhagalpur/Muzaffarpur, paid all fees,"
echo "filed+resolved 2 objections, published answer key v1, ran one allocation pass, and registered 2 webhooks."
echo "Note: admit card PDF generation and OMR batch upload need MinIO, which this environment can't reach -"
echo "those pieces are left pending/retrying in broker.events, which is expected here."
