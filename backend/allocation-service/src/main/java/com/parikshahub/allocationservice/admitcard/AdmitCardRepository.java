package com.parikshahub.allocationservice.admitcard;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

@Repository
public class AdmitCardRepository {

    private final JdbcTemplate jdbcTemplate;

    public AdmitCardRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * True if this exact (candidate, version) admit card has already been
     * generated. SeatAllocatedEventHandler checks this before doing any work,
     * so if EventPoller redelivers a SEAT_ALLOCATED event (e.g. the handler
     * finished but the service crashed before marking the event DONE), we
     * skip straight past the QR/PDF/upload work instead of redoing it.
     */
    public boolean existsForCandidateAndVersion(long candidateId, int version) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM alloc.admit_cards WHERE candidate_id = ? AND version = ?",
                Integer.class, candidateId, version);
        return count != null && count > 0;
    }

    public void insert(long candidateId, long seatId, int version, String qrToken, String storageKey) {
        jdbcTemplate.update(
                "INSERT INTO alloc.admit_cards (candidate_id, seat_id, version, qr_token, storage_key, status) " +
                "VALUES (?, ?, ?, ?, ?, 'ACTIVE')",
                candidateId, seatId, version, qrToken, storageKey);
    }

    /** At most one row should ever be ACTIVE per candidate - that's what a replacement flips. */
    public Optional<AdmitCard> findActiveByCandidateId(long candidateId) {
        List<AdmitCard> rows = jdbcTemplate.query(
                "SELECT id, candidate_id, seat_id, version, qr_token, storage_key, status " +
                "FROM alloc.admit_cards WHERE candidate_id = ? AND status = 'ACTIVE'",
                this::mapRow, candidateId);
        return rows.stream().findFirst();
    }

    /** Used by the public verify/scan endpoint - looks up by the QR token, not the candidate id. */
    public Optional<AdmitCard> findByQrToken(String qrToken) {
        List<AdmitCard> rows = jdbcTemplate.query(
                "SELECT id, candidate_id, seat_id, version, qr_token, storage_key, status " +
                "FROM alloc.admit_cards WHERE qr_token = ?",
                this::mapRow, qrToken);
        return rows.stream().findFirst();
    }

    /**
     * Flips the candidate's current admit card to INVALID. The
     * "WHERE status = 'ACTIVE'" is the same compare-and-set pattern used for
     * objection resolution: if two replacement requests for the same
     * candidate race, only the first actually changes a row: the second
     * sees 0 rows affected and must not queue a second replacement.
     * This UPDATE is what makes an old admit card "immediately show as
     * INVALID everywhere" - a scanner checking qr_token sees the new status
     * the instant this transaction commits, with no dependency on the new
     * card having been generated yet.
     */
    public int invalidateActive(long candidateId) {
        return jdbcTemplate.update(
                "UPDATE alloc.admit_cards SET status = 'INVALID' WHERE candidate_id = ? AND status = 'ACTIVE'",
                candidateId);
    }

    private AdmitCard mapRow(ResultSet rs, int rowNum) throws SQLException {
        AdmitCard card = new AdmitCard();
        card.setId(rs.getLong("id"));
        card.setCandidateId(rs.getLong("candidate_id"));
        card.setSeatId(rs.getLong("seat_id"));
        card.setVersion(rs.getInt("version"));
        card.setQrToken(rs.getString("qr_token"));
        card.setStorageKey(rs.getString("storage_key"));
        card.setStatus(rs.getString("status"));
        return card;
    }
}
