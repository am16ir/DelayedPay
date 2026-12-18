package com.DelayedPay.DelayedPay.billercatalog.application;

import com.DelayedPay.DelayedPay.billercatalog.domain.Biller;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerCatalog;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BillerAdminService {

    private static final String COMPONENT = "BILLER_CATALOG";

    private final BillerCatalog catalog;
    private final JdbcTemplate jdbcTemplate;

    public BillerAdminService(BillerCatalog catalog, JdbcTemplate jdbcTemplate) {
        this.catalog = catalog;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public Biller add(String actorId, Biller biller, String feeType) {
        Biller saved = catalog.addBiller(biller, feeType);
        audit(actorId, saved.code(), "BILLER_ADDED", "feeType=" + feeType);
        return saved;
    }

    @Transactional
    public Biller edit(String actorId, String code, String name, String category, String apiVersion) {
        Biller saved = catalog.editBiller(code, name, category, apiVersion);
        audit(actorId, code, "BILLER_EDITED", name + "|" + category + "|" + apiVersion);
        return saved;
    }

    @Transactional
    public Biller setActive(String actorId, String code, boolean active) {
        Biller saved = catalog.setActive(code, active);
        audit(actorId, code, active ? "BILLER_ENABLED" : "BILLER_DISABLED", "active=" + active);
        return saved;
    }

    private void audit(String actorId, String code, String reasonCode, String details) {
        jdbcTemplate.update(
                "INSERT INTO audit_logs (audit_id, actor_id, actor_component, target_entity_type,"
                        + " target_entity_id, reason_code, details) VALUES (?, ?, ?, 'BILLER', ?, ?, ?)",
                UUID.randomUUID(),
                actorId,
                COMPONENT,
                code,
                reasonCode,
                details);
    }
}