package com.parikshahub.scoringresultsservice.omr;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

@Repository
public class OmrBatchRepository {

    private final JdbcTemplate jdbcTemplate;

    public OmrBatchRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<OmrBatch> findBySha256(String fileSha256) {
        List<OmrBatch> rows = jdbcTemplate.query(
                "SELECT id, file_sha256, original_filename, storage_key, status " +
                "FROM scoring.omr_batches WHERE file_sha256 = ?",
                this::mapRow, fileSha256);
        return rows.stream().findFirst();
    }

    /**
     * Inserts a batch row unless one with this file hash already exists.
     * ON CONFLICT (file_sha256) DO NOTHING is the dedupe guard: if the MinIO
     * upload in OmrBatchService.upload() succeeded but the service crashed
     * before this insert committed, a retry re-uploads the identical bytes
     * (harmless - same content-addressed key) and then lands here safely.
     */
    public Optional<Long> insertIfAbsent(String fileSha256, String originalFilename, String storageKey) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int rowsAffected = jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO scoring.omr_batches (file_sha256, original_filename, storage_key) " +
                    "VALUES (?, ?, ?) " +
                    "ON CONFLICT (file_sha256) DO NOTHING",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, fileSha256);
            ps.setString(2, originalFilename);
            ps.setString(3, storageKey);
            return ps;
        }, keyHolder);

        if (rowsAffected == 0) {
            return Optional.empty();
        }
        return Optional.of(((Number) keyHolder.getKeys().get("id")).longValue());
    }

    public java.util.Optional<OmrBatch> findById(long id) {
        List<OmrBatch> rows = jdbcTemplate.query(
                "SELECT id, file_sha256, original_filename, storage_key, status " +
                "FROM scoring.omr_batches WHERE id = ?",
                this::mapRow, id);
        return rows.stream().findFirst();
    }

    /** CAS guard: a batch is only ever marked PROCESSED once, even if its event is redelivered. */
    public int markProcessed(long id) {
        return jdbcTemplate.update(
                "UPDATE scoring.omr_batches SET status = 'PROCESSED', processed_at = now() " +
                "WHERE id = ? AND status != 'PROCESSED'",
                id);
    }

    private OmrBatch mapRow(ResultSet rs, int rowNum) throws SQLException {
        OmrBatch batch = new OmrBatch();
        batch.setId(rs.getLong("id"));
        batch.setFileSha256(rs.getString("file_sha256"));
        batch.setOriginalFilename(rs.getString("original_filename"));
        batch.setStorageKey(rs.getString("storage_key"));
        batch.setStatus(rs.getString("status"));
        return batch;
    }
}
