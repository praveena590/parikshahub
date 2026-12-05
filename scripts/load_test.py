#!/usr/bin/env python3
"""
Load test for ParikshaHub's backend, using only the Python standard library
(no extra installs needed - this sandbox has no package-manager access).

Covers two things:
1. Throughput/latency under concurrent load on a representative read and a
   representative write endpoint.
2. A genuine concurrency correctness test: many threads fire the SAME
   idempotency key at the payment endpoint simultaneously, and we verify in
   the database that exactly one payment row exists afterward - this is a
   much stronger test than sequential idempotency checks, since it exercises
   the actual race window the ON CONFLICT DO NOTHING guard is built for.

Usage: python3 scripts/load_test.py
"""

import json
import statistics
import subprocess
import time
import urllib.request
import uuid
from concurrent.futures import ThreadPoolExecutor, as_completed

BASE_URL = "http://localhost:8085"


def request(method, path, body=None, headers=None):
    url = BASE_URL + path
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    for k, v in (headers or {}).items():
        req.add_header(k, v)
    start = time.monotonic()
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            resp.read()
            status = resp.status
    except urllib.error.HTTPError as e:
        e.read()
        status = e.code
    elapsed_ms = (time.monotonic() - start) * 1000
    return status, elapsed_ms


def run_load(name, fn, concurrency, total_requests):
    print(f"\n=== {name} ===")
    print(f"concurrency={concurrency}, total_requests={total_requests}")
    latencies = []
    statuses = {}
    start = time.monotonic()
    with ThreadPoolExecutor(max_workers=concurrency) as pool:
        futures = [pool.submit(fn, i) for i in range(total_requests)]
        for f in as_completed(futures):
            status, elapsed_ms = f.result()
            latencies.append(elapsed_ms)
            statuses[status] = statuses.get(status, 0) + 1
    wall_seconds = time.monotonic() - start

    latencies.sort()
    p50 = latencies[int(len(latencies) * 0.50)]
    p95 = latencies[int(len(latencies) * 0.95)]
    p99 = latencies[min(int(len(latencies) * 0.99), len(latencies) - 1)]
    rps = total_requests / wall_seconds

    print(f"wall clock: {wall_seconds:.2f}s")
    print(f"throughput: {rps:.1f} req/sec")
    print(f"latency p50={p50:.1f}ms p95={p95:.1f}ms p99={p99:.1f}ms "
          f"min={min(latencies):.1f}ms max={max(latencies):.1f}ms "
          f"mean={statistics.mean(latencies):.1f}ms")
    print(f"status codes: {statuses}")
    return {"rps": rps, "p50": p50, "p95": p95, "p99": p99, "statuses": statuses}


def psql(sql):
    result = subprocess.run(
        ["docker", "exec", "parikshahub-postgres", "psql", "-U", "pariksha",
         "-d", "parikshahub", "-t", "-A", "-c", sql],
        capture_output=True, text=True,
    )
    return result.stdout.strip()


# --- Test 1: read-heavy load on a simple GET endpoint ---------------------
def read_candidate(i):
    return request("GET", "/api/candidates/1")


# --- Test 2: write load registering distinct candidates -------------------
def register_candidate(i):
    body = {
        "fullName": f"Load Test {i}",
        "email": f"loadtest{i}-{uuid.uuid4()}@example.com",
        "phone": f"90000{i:05d}",
        "districtPreference": "Patna",
        "accessibilityNeeds": False,
    }
    return request("POST", "/api/candidates", body)


# --- Test 3: the real correctness test - concurrent SAME idempotency key --
SHARED_IDEMPOTENCY_KEY = str(uuid.uuid4())
CONCURRENCY_CANDIDATE_ID = None


def pay_with_shared_key(i):
    return request(
        "POST", f"/api/candidates/{CONCURRENCY_CANDIDATE_ID}/payments",
        headers={"Idempotency-Key": SHARED_IDEMPOTENCY_KEY},
    )


if __name__ == "__main__":
    print("ParikshaHub load test")
    print(f"target: {BASE_URL}")

    run_load("Read: GET /api/candidates/1", read_candidate, concurrency=20, total_requests=300)

    run_load("Write: POST /api/candidates (unique candidates)", register_candidate,
              concurrency=20, total_requests=300)

    # Set up a fresh candidate for the concurrency-correctness test.
    status, _ = request("POST", "/api/candidates", {
        "fullName": "Concurrency Test Candidate", "email": f"concurrency-{uuid.uuid4()}@example.com",
        "phone": "9000099999", "districtPreference": "Patna", "accessibilityNeeds": False,
    })
    reg_resp = urllib.request.urlopen(urllib.request.Request(
        BASE_URL + "/api/candidates",
        data=json.dumps({
            "fullName": "Concurrency Test Candidate 2",
            "email": f"concurrency2-{uuid.uuid4()}@example.com",
            "phone": "9000088888", "districtPreference": "Patna", "accessibilityNeeds": False,
        }).encode(),
        headers={"Content-Type": "application/json"}, method="POST"))
    CONCURRENCY_CANDIDATE_ID = json.load(reg_resp)["id"]
    print(f"\nConcurrency test candidate id: {CONCURRENCY_CANDIDATE_ID}")

    result = run_load(
        f"CORRECTNESS: {50} concurrent payment requests, SAME Idempotency-Key",
        pay_with_shared_key, concurrency=50, total_requests=50,
    )

    payment_count = psql(
        f"SELECT count(*) FROM app.payments WHERE candidate_id={CONCURRENCY_CANDIDATE_ID};"
    )
    print(f"\nPayment rows actually in DB for this candidate: {payment_count}")
    if payment_count == "1":
        print("PASS: 50 concurrent requests with the same Idempotency-Key produced exactly 1 charge.")
    else:
        print(f"FAIL: expected exactly 1 payment row, found {payment_count} - double-charge under concurrency!")
