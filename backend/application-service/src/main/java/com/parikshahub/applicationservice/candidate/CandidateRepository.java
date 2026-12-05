package com.parikshahub.applicationservice.candidate;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

@Repository
public class CandidateRepository {

    private final JdbcTemplate jdbcTemplate;

    public CandidateRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Candidate insert(Candidate candidate) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO app.candidates (full_name, email, phone, district_preference, accessibility_needs) " +
                    "VALUES (?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, candidate.getFullName());
            ps.setString(2, candidate.getEmail());
            ps.setString(3, candidate.getPhone());
            ps.setString(4, candidate.getDistrictPreference());
            ps.setBoolean(5, candidate.isAccessibilityNeeds());
            return ps;
        }, keyHolder);

        candidate.setId(((Number) keyHolder.getKeys().get("id")).longValue());
        return candidate;
    }

    public Candidate findById(long id) {
        return jdbcTemplate.queryForObject(
                "SELECT id, full_name, email, phone, district_preference, accessibility_needs " +
                "FROM app.candidates WHERE id = ?",
                this::mapRow,
                id);
    }

    private Candidate mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new Candidate(
                rs.getLong("id"),
                rs.getString("full_name"),
                rs.getString("email"),
                rs.getString("phone"),
                rs.getString("district_preference"),
                rs.getBoolean("accessibility_needs"));
    }
}
