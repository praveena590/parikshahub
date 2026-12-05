package com.parikshahub.notifyservice.webhook;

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
public class WebhookSubscriptionRepository {

    private final JdbcTemplate jdbcTemplate;

    public WebhookSubscriptionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public long insert(String departmentName, String url, String secret) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO notify.webhook_subscriptions (department_name, url, secret) VALUES (?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, departmentName);
            ps.setString(2, url);
            ps.setString(3, secret);
            return ps;
        }, keyHolder);
        return ((Number) keyHolder.getKeys().get("id")).longValue();
    }

    public List<WebhookSubscription> findAll() {
        return jdbcTemplate.query(
                "SELECT id, department_name, url, secret FROM notify.webhook_subscriptions",
                this::mapRow);
    }

    public Optional<WebhookSubscription> findById(long id) {
        List<WebhookSubscription> rows = jdbcTemplate.query(
                "SELECT id, department_name, url, secret FROM notify.webhook_subscriptions WHERE id = ?",
                this::mapRow, id);
        return rows.stream().findFirst();
    }

    private WebhookSubscription mapRow(ResultSet rs, int rowNum) throws SQLException {
        WebhookSubscription subscription = new WebhookSubscription();
        subscription.setId(rs.getLong("id"));
        subscription.setDepartmentName(rs.getString("department_name"));
        subscription.setUrl(rs.getString("url"));
        subscription.setSecret(rs.getString("secret"));
        return subscription;
    }
}
