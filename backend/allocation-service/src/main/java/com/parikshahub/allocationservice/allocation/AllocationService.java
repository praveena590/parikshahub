package com.parikshahub.allocationservice.allocation;

import com.parikshahub.allocationservice.eligibility.EligibleCandidate;
import com.parikshahub.allocationservice.eligibility.EligibleCandidateRepository;
import com.parikshahub.common.events.EventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class AllocationService {

    // Arbitrary fixed key identifying "an allocation run" for Postgres's
    // advisory lock - any long works, it just needs to be the same constant
    // every time so concurrent callers contend on the same lock.
    private static final long ALLOCATION_RUN_LOCK_KEY = 42_001L;

    private final JdbcTemplate jdbcTemplate;
    private final EligibleCandidateRepository eligibleCandidateRepository;
    private final SeatRepository seatRepository;
    private final AllocationRepository allocationRepository;
    private final EventPublisher eventPublisher;

    public AllocationService(JdbcTemplate jdbcTemplate,
                              EligibleCandidateRepository eligibleCandidateRepository,
                              SeatRepository seatRepository,
                              AllocationRepository allocationRepository,
                              EventPublisher eventPublisher) {
        this.jdbcTemplate = jdbcTemplate;
        this.eligibleCandidateRepository = eligibleCandidateRepository;
        this.seatRepository = seatRepository;
        this.allocationRepository = allocationRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public AllocationRunResult runAllocation() {
        // Holds this transaction's advisory lock until commit/rollback. If a
        // second allocation run is triggered while one is already in
        // progress, it simply waits here instead of both runs reading the
        // same "available" seats and double-booking one.
        jdbcTemplate.query(
                "SELECT pg_advisory_xact_lock(?)",
                ps -> ps.setLong(1, ALLOCATION_RUN_LOCK_KEY),
                rs -> null);

        List<EligibleCandidate> candidates = eligibleCandidateRepository.findUnallocatedOrderedForAllocation();
        List<SeatWithDistrict> seats = seatRepository.findAvailableSeatsOrderedForAllocation();

        // Split available seats into per-district queues, further split by
        // accessible/regular. Keeping the two pools separate means a seat
        // reserved as accessible can never be handed to a candidate who
        // doesn't need it, and a regular seat is never wasted on a candidate
        // who does - each candidate only ever draws from the pool that
        // actually matches their need.
        Map<String, Deque<SeatWithDistrict>> accessibleByDistrict = new HashMap<>();
        Map<String, Deque<SeatWithDistrict>> regularByDistrict = new HashMap<>();
        for (SeatWithDistrict seat : seats) {
            Map<String, Deque<SeatWithDistrict>> bucket = seat.accessible() ? accessibleByDistrict : regularByDistrict;
            bucket.computeIfAbsent(seat.district(), district -> new ArrayDeque<>()).add(seat);
        }

        int allocatedCount = 0;
        List<Long> unallocatedCandidateIds = new ArrayList<>();

        // candidates is already sorted (district, payment time, candidate id)
        // and seats within each pool are already sorted (centre id, seat
        // number), so polling the next seat off the front of a deque for
        // each candidate in turn is a deterministic, reproducible match.
        for (EligibleCandidate candidate : candidates) {
            Map<String, Deque<SeatWithDistrict>> pools = candidate.isRequiresAccessibility()
                    ? accessibleByDistrict
                    : regularByDistrict;
            Deque<SeatWithDistrict> pool = pools.get(candidate.getDistrictPreference());
            SeatWithDistrict seat = (pool == null) ? null : pool.poll();

            if (seat == null) {
                // No matching seat left in this candidate's district. We
                // leave them unallocated rather than assign the wrong seat
                // type or district - they stay "unallocated" in
                // alloc.allocations and a later run (once more capacity
                // exists) will pick them up.
                unallocatedCandidateIds.add(candidate.getCandidateId());
                continue;
            }

            allocationRepository.insert(candidate.getCandidateId(), seat.id(), seat.centreId());
            allocatedCount++;

            // Admit card generation is a separate, potentially slow step
            // (QR encoding, PDF rendering, an upload to MinIO) - we don't do
            // it inline here. Publishing this event (same transaction as the
            // allocation insert, so it can't be lost) hands it off to
            // EventPoller/SeatAllocatedEventHandler, which can retry or
            // resume it independently if it crashes partway through.
            eventPublisher.publish("allocation-service", "SEAT_ALLOCATED", Map.of(
                    "candidateId", candidate.getCandidateId(),
                    "seatId", seat.id()
            ));
        }

        return new AllocationRunResult(allocatedCount, unallocatedCandidateIds);
    }
}
