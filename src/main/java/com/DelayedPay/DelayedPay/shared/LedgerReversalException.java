package com.DelayedPay.DelayedPay.shared;

import java.util.UUID;

public class LedgerReversalException extends RuntimeException {

  private final UUID originalEntryId;

  public LedgerReversalException(UUID originalEntryId, String message) {
    super(message);
    this.originalEntryId = originalEntryId;
  }

  public UUID getOriginalEntryId() {
    return originalEntryId;
  }
}
