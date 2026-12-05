package com.parikshahub.allocationservice.allocation;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class SeatRepository {

    private final JdbcTemplate jdbcTemplate;

    public SeatRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Seats with no row yet in alloc.allocations, ordered deterministically
     * (by centre id, then seat number) so that handing them out in this
     * order is reproducible across runs.
     */
    public List<SeatWithDistrict> findAvailableSeatsOrderedForAllocation() {
        return jdbcTemplate.query(
                "SELECT s.id, s.centre_id, c.district, s.seat_number, s.is_accessible " +
                "FROM alloc.seats s " +
                "JOIN alloc.centres c ON c.id = s.centre_id " +
                "LEFT JOIN alloc.allocations a ON a.seat_id = s.id " +
                "WHERE a.id IS NULL " +
                "ORDER BY c.district ASC, s.centre_id ASC, s.seat_number ASC",
                (rs, rowNum) -> new SeatWithDistrict(
                        rs.getLong("id"),
                        rs.getLong("centre_id"),
                        rs.getString("district"),
                        rs.getString("seat_number"),
                        rs.getBoolean("is_accessible")));
    }

    /** Looked up by SeatAllocatedEventHandler to render the admit card's seat/centre text. */
    public Optional<SeatDetail> findDetailById(long seatId) {
        List<SeatDetail> rows = jdbcTemplate.query(
                "SELECT s.id AS seat_id, s.seat_number, c.id AS centre_id, c.name AS centre_name, c.district " +
                "FROM alloc.seats s JOIN alloc.centres c ON c.id = s.centre_id " +
                "WHERE s.id = ?",
                (rs, rowNum) -> new SeatDetail(
                        rs.getLong("seat_id"),
                        rs.getString("seat_number"),
                        rs.getLong("centre_id"),
                        rs.getString("centre_name"),
                        rs.getString("district")),
                seatId);
        return rows.stream().findFirst();
    }
}
