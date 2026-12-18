package com.DelayedPay.DelayedPay.billinquiry.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.DelayedPay.DelayedPay.billinquiry.domain.BillInquiryQuote;
import com.DelayedPay.DelayedPay.billinquiry.domain.BillInquiryQuoteRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class JdbcBillInquiryQuoteRepositoryIntegrationTest {

  private static final UUID USER_ID = UUID.fromString("11111111-1111-1111-1111-111111111102");
  private static final UUID INQUIRY_ID = UUID.fromString("99999999-9999-9999-9999-999999999901");

  @Autowired private BillInquiryQuoteRepository repository;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void persistsQuoteWithAmountsPromoFlagAndExpiry() {
    Instant createdAt = Instant.parse("2026-12-18T10:00:00Z");
    Instant expiresAt = Instant.parse("2026-12-18T10:15:00Z");
    BillInquiryQuote quote =
        new BillInquiryQuote(
            INQUIRY_ID,
            USER_ID,
            "ELECTROCO",
            "ElectroCo",
            "100123",
            "MTR-1",
            new BigDecimal("250.00"),
            new BigDecimal("0.00"),
            new BigDecimal("250.00"),
            true,
            createdAt,
            expiresAt);

    repository.save(quote);

    Map<String, Object> row =
        jdbcTemplate.queryForMap(
            "SELECT inquiry_id, user_id, biller_code, biller_name, bill_ref, biller_reference,"
                + " principal_amount, service_fee, total_amount, promo_applied, created_at,"
                + " expires_at FROM bill_inquiry_quotes WHERE inquiry_id = ?",
            INQUIRY_ID);
    assertEquals(INQUIRY_ID, row.get("inquiry_id"));
    assertEquals(USER_ID, row.get("user_id"));
    assertEquals("ELECTROCO", row.get("biller_code"));
    assertEquals("ElectroCo", row.get("biller_name"));
    assertEquals("100123", row.get("bill_ref"));
    assertEquals("MTR-1", row.get("biller_reference"));
    assertEquals(new BigDecimal("250.00"), row.get("principal_amount"));
    assertEquals(new BigDecimal("0.00"), row.get("service_fee"));
    assertEquals(new BigDecimal("250.00"), row.get("total_amount"));
    assertEquals(true, row.get("promo_applied"));
    assertEquals(Timestamp.from(createdAt), row.get("created_at"));
    assertEquals(Timestamp.from(expiresAt), row.get("expires_at"));
  }
}
