package com.DelayedPay.DelayedPay.shared;

import com.DelayedPay.DelayedPay.accounts.domain.HoldStatus;
import java.util.UUID;

public class InvalidHoldStateException extends RuntimeException {

  private final UUID billPaymentTransactionId;
  private final HoldStatus currentStatus;

  public InvalidHoldStateException(UUID billPaymentTransactionId, String message) {
    super(message);
    this.billPaymentTransactionId = billPaymentTransactionId;
    this.currentStatus = null;
  }

  public InvalidHoldStateException(
      UUID billPaymentTransactionId, HoldStatus currentStatus, String message) {
    super(message);
    this.billPaymentTransactionId = billPaymentTransactionId;
    this.currentStatus = currentStatus;
  }

  public UUID getBillPaymentTransactionId() {
    return billPaymentTransactionId;
  }

  public HoldStatus getCurrentStatus() {
    return currentStatus;
  }
}
