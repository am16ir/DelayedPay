package com.DelayedPay.DelayedPay.billinquiry.infrastructure;

import com.DelayedPay.DelayedPay.billinquiry.domain.BillInquiryQuote;
import com.DelayedPay.DelayedPay.billinquiry.domain.BillInquiryQuoteRepository;
import java.sql.Timestamp;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class JdbcBillInquiryQuoteRepository implements BillInquiryQuoteRepository {

  private final JdbcTemplate jdbcTemplate;

  public JdbcBillInquiryQuoteRepository(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public void save(BillInquiryQuote quote) {
    jdbcTemplate.update(
        "INSERT INTO bill_inquiry_quotes (inquiry_id, user_id, biller_code, biller_name,"
            + " bill_ref, biller_reference, principal_amount, service_fee, total_amount,"
            + " promo_applied, created_at, expires_at)"
            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        quote.inquiryId(),
        quote.userId(),
        quote.billerCode(),
        quote.billerName(),
        quote.billRef(),
        quote.billerReference(),
        quote.principalAmount(),
        quote.serviceFee(),
        quote.totalAmount(),
        quote.promoApplied(),
        Timestamp.from(quote.createdAt()),
        Timestamp.from(quote.expiresAt()));
  }
}
