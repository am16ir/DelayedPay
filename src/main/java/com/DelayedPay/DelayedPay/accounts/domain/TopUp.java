package com.DelayedPay.DelayedPay.accounts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "top_ups")
public class TopUp {

  @Id
  @Column(name = "transaction_id", nullable = false, updatable = false)
  private UUID transactionId;

  @Column(name = "pos_terminal_account_id", updatable = false)
  private UUID posTerminalAccountId;

  @Enumerated(EnumType.STRING)
  @Column(name = "channel", length = 20, nullable = false, updatable = false)
  private TopUpChannel channel;

  @Column(name = "card_last4", length = 4, updatable = false)
  private String cardLast4;

  @Column(name = "external_auth_ref", length = 128, updatable = false)
  private String externalAuthRef;

  protected TopUp() {}

  public TopUp(
      UUID transactionId,
      UUID posTerminalAccountId,
      TopUpChannel channel,
      String cardLast4,
      String externalAuthRef) {
    this.transactionId = Objects.requireNonNull(transactionId, "transactionId must not be null");
    this.posTerminalAccountId = posTerminalAccountId;
    this.channel = Objects.requireNonNull(channel, "channel must not be null");
    this.cardLast4 = cardLast4;
    this.externalAuthRef = externalAuthRef;
  }

  public UUID getTransactionId() {
    return transactionId;
  }

  public UUID getPosTerminalAccountId() {
    return posTerminalAccountId;
  }

  public TopUpChannel getChannel() {
    return channel;
  }

  public String getCardLast4() {
    return cardLast4;
  }

  public String getExternalAuthRef() {
    return externalAuthRef;
  }
}
