package com.DelayedPay.DelayedPay.payment.domain.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.DelayedPay.DelayedPay.payment.domain.InvalidPaymentStateTransitionException;
import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class PaymentStateMachineTest {

  private static final Map<String, Function<PaymentLifecycleState, PaymentState>> EVENTS =
      Map.of(
          "FUNDS_HELD", PaymentLifecycleState::onFundsHeld,
          "REJECTED", PaymentLifecycleState::onRejected,
          "SENT_TO_BILLER", PaymentLifecycleState::onSentToBiller,
          "BILLER_CONFIRMED", PaymentLifecycleState::onBillerConfirmed,
          "BILLER_REFUSED", PaymentLifecycleState::onBillerRefused,
          "TIMEOUT", PaymentLifecycleState::onTimeout,
          "HOLD_RELEASED", PaymentLifecycleState::onHoldReleased);

  @Test
  void allowsAllValidTransitionsAndRejectsAllOthers() {
    Map<PaymentState, Map<String, PaymentState>> allowed =
        Map.of(
            PaymentState.INITIATED,
            Map.of(
                "FUNDS_HELD", PaymentState.FUNDS_HELD,
                "REJECTED", PaymentState.REJECTED),
            PaymentState.FUNDS_HELD,
            Map.of("SENT_TO_BILLER", PaymentState.SENT_TO_BILLER),
            PaymentState.SENT_TO_BILLER,
            Map.of(
                "BILLER_CONFIRMED", PaymentState.COMPLETED,
                "BILLER_REFUSED", PaymentState.FAILED,
                "TIMEOUT", PaymentState.UNKNOWN),
            PaymentState.UNKNOWN,
            Map.of(
                "BILLER_CONFIRMED", PaymentState.COMPLETED,
                "BILLER_REFUSED", PaymentState.FAILED),
            PaymentState.FAILED,
            Map.of("HOLD_RELEASED", PaymentState.REFUNDED),
            PaymentState.COMPLETED,
            Map.of(),
            PaymentState.REJECTED,
            Map.of(),
            PaymentState.REFUNDED,
            Map.of());

    for (PaymentState current : PaymentState.values()) {
      PaymentLifecycleState handler = PaymentStateMachine.of(current);
      assertEquals(current, handler.state());

      Map<String, PaymentState> expected = allowed.get(current);
      for (Map.Entry<String, Function<PaymentLifecycleState, PaymentState>> entry :
          EVENTS.entrySet()) {
        String event = entry.getKey();
        if (expected.containsKey(event)) {
          assertEquals(expected.get(event), entry.getValue().apply(handler));
        } else {
          InvalidPaymentStateTransitionException ex =
              assertThrows(
                  InvalidPaymentStateTransitionException.class,
                  () -> entry.getValue().apply(handler));
          assertEquals(current, ex.getCurrentState());
          assertEquals(event, ex.getEvent());
        }
      }
    }
  }

  @Test
  void rejectsNullState() {
    assertThrows(NullPointerException.class, () -> PaymentStateMachine.of(null));
  }
}
