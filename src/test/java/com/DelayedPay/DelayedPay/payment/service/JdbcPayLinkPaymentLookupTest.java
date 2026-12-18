package com.DelayedPay.DelayedPay.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.reconciliation.domain.PayLinkPaymentRecord;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

class JdbcPayLinkPaymentLookupTest {

  private static final LocalDate DATE = LocalDate.of(2026, 12, 17);

  @Test
  void rejectsNullAndBlankBillerCode() {
    NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    JdbcPayLinkPaymentLookup lookup = new JdbcPayLinkPaymentLookup(jdbc);

    assertThrows(IllegalArgumentException.class, () -> lookup.findPaymentsForDate(null, DATE));
    assertThrows(IllegalArgumentException.class, () -> lookup.findPaymentsForDate("", DATE));
    assertThrows(IllegalArgumentException.class, () -> lookup.findPaymentsForDate("   ", DATE));

    verifyNoInteractions(jdbc);
  }

  @Test
  void rejectsNullDate() {
    NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    JdbcPayLinkPaymentLookup lookup = new JdbcPayLinkPaymentLookup(jdbc);

    IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class, () -> lookup.findPaymentsForDate("ELECTROCO", null));

    assertEquals("Date must not be null", error.getMessage());
    verifyNoInteractions(jdbc);
  }

  @SuppressWarnings("unchecked")
  @Test
  void trimsAndUppercasesBillerCodeAndUsesCairoStartInclusiveEndExclusiveBounds() {
    NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    when(jdbc.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
        .thenReturn(List.of());
    JdbcPayLinkPaymentLookup lookup = new JdbcPayLinkPaymentLookup(jdbc);

    List<PayLinkPaymentRecord> results = lookup.findPaymentsForDate("  electroco  ", DATE);

    assertTrue(results.isEmpty());
    ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
    ArgumentCaptor<MapSqlParameterSource> paramsCaptor =
        ArgumentCaptor.forClass(MapSqlParameterSource.class);
    verify(jdbc).query(sqlCaptor.capture(), paramsCaptor.capture(), any(RowMapper.class));

    String sql = sqlCaptor.getValue();
    assertTrue(sql.contains("UPPER(b.code) = :billerCode"));
    assertTrue(sql.contains("t.created_at >= :startInclusive"));
    assertTrue(sql.contains("t.created_at < :endExclusive"));

    MapSqlParameterSource params = paramsCaptor.getValue();
    assertEquals("ELECTROCO", params.getValue("billerCode"));
    assertEquals(OffsetDateTime.parse("2026-12-16T22:00:00Z"), params.getValue("startInclusive"));
    assertEquals(OffsetDateTime.parse("2026-12-17T22:00:00Z"), params.getValue("endExclusive"));
  }

  @Test
  void usesCairoUtcBoundsOnSpringForwardDstDate() {
    MapSqlParameterSource params = captureParametersFor(LocalDate.of(2026, 4, 24));

    assertEquals(OffsetDateTime.parse("2026-04-23T22:00:00Z"), params.getValue("startInclusive"));
    assertEquals(OffsetDateTime.parse("2026-04-24T21:00:00Z"), params.getValue("endExclusive"));
  }

  @Test
  void usesCairoUtcBoundsOnFallBackDstDate() {
    MapSqlParameterSource params = captureParametersFor(LocalDate.of(2026, 10, 29));

    assertEquals(OffsetDateTime.parse("2026-10-28T21:00:00Z"), params.getValue("startInclusive"));
    assertEquals(OffsetDateTime.parse("2026-10-29T22:00:00Z"), params.getValue("endExclusive"));
  }

  @SuppressWarnings("unchecked")
  @Test
  void mapsRowsToPayLinkPaymentRecords() throws Exception {
    NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    when(jdbc.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
        .thenAnswer(invocation -> {
          RowMapper<PayLinkPaymentRecord> mapper =
              (RowMapper<PayLinkPaymentRecord>) invocation.getArgument(2);
          ResultSet resultSet = mock(ResultSet.class);
          when(resultSet.getString("payment_reference")).thenReturn("PAY-1");
          when(resultSet.getString("biller_code")).thenReturn("ELECTROCO");
          when(resultSet.getString("state")).thenReturn("UNKNOWN");
          when(resultSet.getBigDecimal("principal_amount")).thenReturn(new BigDecimal("125.50"));
          return List.of(mapper.mapRow(resultSet, 0));
        });
    JdbcPayLinkPaymentLookup lookup = new JdbcPayLinkPaymentLookup(jdbc);

    List<PayLinkPaymentRecord> results = lookup.findPaymentsForDate("electroco", DATE);

    assertEquals(
        List.of(
            new PayLinkPaymentRecord(
                "PAY-1", "ELECTROCO", PaymentState.UNKNOWN, new BigDecimal("125.50"))),
        results);
  }

  @SuppressWarnings("unchecked")
  private static MapSqlParameterSource captureParametersFor(LocalDate date) {
    NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    when(jdbc.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
        .thenReturn(List.of());
    JdbcPayLinkPaymentLookup lookup = new JdbcPayLinkPaymentLookup(jdbc);

    lookup.findPaymentsForDate("ELECTROCO", date);

    ArgumentCaptor<MapSqlParameterSource> paramsCaptor =
        ArgumentCaptor.forClass(MapSqlParameterSource.class);
    verify(jdbc).query(anyString(), paramsCaptor.capture(), any(RowMapper.class));
    return paramsCaptor.getValue();
  }
}
