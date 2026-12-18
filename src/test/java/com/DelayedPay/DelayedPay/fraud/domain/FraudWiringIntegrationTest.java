package com.DelayedPay.DelayedPay.fraud.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.DelayedPay.DelayedPay.fraud.domain.FraudCheckChain;
import com.DelayedPay.DelayedPay.shared.dto.PaymentCheckContext;
import com.DelayedPay.DelayedPay.shared.errors.RejectReason;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class FraudWiringIntegrationTest {

  private static final String AGENT_USER = "11111111-1111-1111-1111-111111111102";
  private static final String POS_ACCOUNT = "33333333-3333-3333-3333-333333333301";

  @Autowired private FraudCheckChain chain;

  private PaymentCheckContext ctx(String amount) {
    return new PaymentCheckContext(AGENT_USER, POS_ACCOUNT, new BigDecimal(amount), "key");
  }

  @Test
  void normalPaymentPassesEveryCheck() {
    assertEquals(Optional.empty(), chain.runChecks(ctx("100.00")));
  }

  @Test
  void tooSmallPaymentIsRejected() {
    assertEquals(Optional.of(RejectReason.BELOW_MIN_AMOUNT), chain.runChecks(ctx("4.99")));
  }

  @Test
  void tooLargePaymentIsRejected() {
    assertEquals(Optional.of(RejectReason.SINGLE_LIMIT_EXCEEDED), chain.runChecks(ctx("10000.01")));
  }
}
