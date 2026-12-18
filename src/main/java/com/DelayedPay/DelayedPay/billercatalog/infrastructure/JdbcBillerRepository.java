package com.DelayedPay.DelayedPay.billercatalog.infrastructure;

import com.DelayedPay.DelayedPay.billercatalog.domain.Biller;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerInputField;
import java.util.UUID;
@Component
public class JdbcBillerRepository implements BillerRepository {

    private static final String SELECT =
            "SELECT code, name, category, api_version, is_active FROM billers";

    private static final RowMapper<Biller> MAPPER =
            (rs, rowNum) ->
                    new Biller(
                            rs.getString("code"),
                            rs.getString("name"),
                            rs.getString("category"),
                            rs.getString("api_version"),
                            rs.getBoolean("is_active"));

    private final JdbcTemplate jdbcTemplate;

    public JdbcBillerRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<Biller> findAll() {
        return jdbcTemplate.query(SELECT + " ORDER BY name", MAPPER);
    }

    @Override
    public Optional<Biller> findByCode(String code) {
        return jdbcTemplate.query(SELECT + " WHERE code = ?", MAPPER, code).stream().findFirst();
    }

    @Override
    public List<BillerInputField> findInputFields(String code) {
        return jdbcTemplate.query(
                """
                SELECT f.field_key, f.label, f.data_type, f.pattern,
                       f.min_length, f.max_length, f.required
                FROM biller_input_fields f
                JOIN billers b ON b.biller_id = f.biller_id
                WHERE b.code = ?
                ORDER BY f.display_order
                """,
                (rs, rowNum) ->
                        new BillerInputField(
                                rs.getString("field_key"),
                                rs.getString("label"),
                                rs.getString("data_type"),
                                rs.getString("pattern"),
                                (Integer) rs.getObject("min_length"),
                                (Integer) rs.getObject("max_length"),
                                rs.getBoolean("required")),
                code);
    }

    @Override
    public void insert(Biller biller, String feeType) {
        jdbcTemplate.update(
                "INSERT INTO billers (biller_id, code, name, category, api_version, is_active, fee_type)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(),
                biller.code(),
                biller.name(),
                biller.category(),
                biller.apiVersion(),
                biller.active(),
                feeType);
    }

    @Override
    public void update(Biller biller) {
        jdbcTemplate.update(
                "UPDATE billers SET name = ?, category = ?, api_version = ?, is_active = ? WHERE code = ?",
                biller.name(),
                biller.category(),
                biller.apiVersion(),
                biller.active(),
                biller.code());
    }
}