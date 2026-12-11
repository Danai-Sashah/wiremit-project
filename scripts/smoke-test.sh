#!/usr/bin/env bash
# Calls every endpoint against a running stack (seeded with db/data.sql) and
# checks the status codes. Usage: ./scripts/smoke-test.sh [base_url]
set -euo pipefail

BASE="${1:-http://localhost:8080}"
fail=0

check() { # name expected actual
  if [ "$2" = "$3" ]; then echo "PASS  $1 ($3)"; else echo "FAIL  $1: expected $2, got $3"; fail=1; fi
}

code() { curl -s -o /dev/null -w '%{http_code}' "$@"; }

check "GET /health" 200 "$(code "$BASE/health")"
check "GET /swagger-ui/index.html" 200 "$(code "$BASE/swagger-ui/index.html")"
check "GET /v3/api-docs" 200 "$(code "$BASE/v3/api-docs")"

created=$(curl -s -X POST "$BASE/transfers" -H 'Content-Type: application/json' \
  -d '{"customerId":1,"recipientId":1,"amount":100}' -w '\n%{http_code}')
check "POST /transfers valid" 201 "$(echo "$created" | tail -n1)"
body=$(echo "$created" | head -n1)
echo "      $body"
id=$(echo "$body" | sed -E 's/.*"id":([0-9]+).*/\1/')

check "POST /transfers amount=5" 400 "$(code -X POST "$BASE/transfers" -H 'Content-Type: application/json' \
  -d '{"customerId":1,"recipientId":1,"amount":5}')"
check "POST /transfers someone else's recipient" 400 "$(code -X POST "$BASE/transfers" -H 'Content-Type: application/json' \
  -d '{"customerId":1,"recipientId":3,"amount":50}')"
check "GET /transfers/$id" 200 "$(code "$BASE/transfers/$id")"
check "GET /transfers/999999" 404 "$(code "$BASE/transfers/999999")"
check "PATCH /transfers/$id/cancel" 200 "$(code -X PATCH "$BASE/transfers/$id/cancel")"
check "PATCH /transfers/$id/cancel again" 409 "$(code -X PATCH "$BASE/transfers/$id/cancel")"
check "GET /customers/1/transfers" 200 "$(code "$BASE/customers/1/transfers")"
check "GET /customers/1/transfers?status=PENDING" 200 "$(code "$BASE/customers/1/transfers?status=PENDING")"
check "GET /customers/1/transfers?status=NOPE" 400 "$(code "$BASE/customers/1/transfers?status=NOPE")"

exit $fail
