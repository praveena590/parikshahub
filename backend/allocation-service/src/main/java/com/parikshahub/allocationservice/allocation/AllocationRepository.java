package com.parikshahub.allocationservice.allocation;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AllocationRepository {

    private final JdbcTemplate jdbcTemplate;

    public AllocationRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void insert(long candidateId, long seatId, long centreId) {
        // No ON CONFLICT here on purpose: within one allocation run (guarded
        // by the advisory lock in AllocationService) a candidate or seat
        // should never be inserted twice. If it happened anyway, that is a
        // genuine bug worth surfacing as an exception, not silently ignoring.
        jdbcTemplate.update(
                "INSERT INTO alloc.allocations (candidate_id, seat_id, centre_id) VALUES (?, ?, ?)",
                candidateId, seatId, centreId);
    }
}
