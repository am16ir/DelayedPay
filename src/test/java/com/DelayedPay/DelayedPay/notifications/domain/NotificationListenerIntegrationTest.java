package com.DelayedPay.DelayedPay.notifications.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.DelayedPay.DelayedPay.shared.events.PaymentCompletedEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class NotificationListenerIntegrationTest {

  @Autowired ApplicationEventPublisher publisher;
  @Autowired PlatformTransactionManager txManager;
  @Autowired JdbcTemplate jdbc;

  @Test
  void completedEventCreatesSmsAndPushRows() {
    UUID user = UUID.randomUUID(),
        acct = UUID.randomUUID(),
        biller = UUID.randomUUID(),
        tx = UUID.randomUUID();
    // Exactly 13 digits: nanoTime() can be shorter than 13 digits on some machines.
    String suffix =
        String.format(Locale.ROOT, "%013d", Math.floorMod(System.nanoTime(), 10_000_000_000_000L));
    String mobile = "01" + suffix.substring(suffix.length() - 9);
    String nid = "2" + suffix.substring(suffix.length() - 13);

    new TransactionTemplate(txManager)
        .executeWithoutResult(s -> {
          jdbc.update(
              "INSERT INTO users(user_id, full_name, password_hash) VALUES (?, 'T', 'x')", user);
          jdbc.update(
              "INSERT INTO customers(user_id, mobile_number, national_id, date_of_birth) VALUES (?,?,?, DATE '2000-01-01')",
              user,
              mobile,
              nid);
          jdbc.update(
              "INSERT INTO financial_accounts(account_id, account_type) VALUES (?, 'WALLET')",
              acct);
          jdbc.update(
              "INSERT INTO wallets(account_id, wallet_id, customer_id) VALUES (?,?,?)",
              acct,
              UUID.randomUUID(),
              user);
          jdbc.update(
              "INSERT INTO billers(biller_id, code, name, category, api_version) VALUES (?,?,'Test','ELECTRICITY','v1')",
              biller,
              "T" + suffix);
          jdbc.update(
              "INSERT INTO transactions(transaction_id, account_id, transaction_type, idempotency_key, principal_amount, fee_amount, total_amount) VALUES (?,?, 'BILL_PAYMENT','k'||?,100,2.5,102.5)",
              tx,
              acct,
              suffix);
          jdbc.update(
              "INSERT INTO bill_payments(transaction_id, biller_id, payment_reference, bill_ref, subscriber_account, customer_phone) VALUES (?,?,?,?,?,?)",
              tx,
              biller,
              "PAY" + suffix,
              "B1",
              "S1",
              mobile);

          publisher.publishEvent(
              new PaymentCompletedEvent(
                  "PAY" + suffix,
                  tx.toString(),
                  "T" + suffix,
                  "BR1",
                  mobile,
                  new BigDecimal("100.00"),
                  new BigDecimal("2.50"),
                  new BigDecimal("102.50"),
                  Instant.now()));
        });

    Integer rows =
        jdbc.queryForObject(
            "SELECT count(*) FROM notifications WHERE bill_payment_transaction_id = ?",
            Integer.class,
            tx);
    assertEquals(2, rows);
  }
}
