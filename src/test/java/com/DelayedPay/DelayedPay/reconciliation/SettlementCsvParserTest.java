package com.DelayedPay.DelayedPay.reconciliation;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.DelayedPay.DelayedPay.reconciliation.domain.InvalidSettlementFileException;
import com.DelayedPay.DelayedPay.reconciliation.domain.SettlementRecord;
import com.DelayedPay.DelayedPay.reconciliation.service.SettlementCsvParser;

class SettlementCsvParserTest {

  private SettlementCsvParser parser;

  @BeforeEach
  void setUp() {
    parser = new SettlementCsvParser();
  }

  @Test
  void parsesValidSettlementCsvWithHeaderAndExactDecimals() {
    String csv =
        """
        paymentReference,billerReference,amount,status
        PAY-2026-0001,ELC-1001,350.00,SETTLED
        PAY-2026-0002,ELC-1002,125.50,SETTLED
        """;

    List<SettlementRecord> records = parser.parse(csv);

    assertThat(records)
        .containsExactly(
            new SettlementRecord("PAY-2026-0001", "ELC-1001", new BigDecimal("350.00"), "SETTLED"),
            new SettlementRecord("PAY-2026-0002", "ELC-1002", new BigDecimal("125.50"), "SETTLED"));
  }

  @Test
  void trimsWhitespaceAndIgnoresBlankLines() {
    String csv =
        """
        paymentReference, billerReference, amount, status

          PAY-2026-0003 ,  ELC-1003 , 75.25 , settled

        """;

    List<SettlementRecord> records = parser.parse(csv);

    assertThat(records)
        .containsExactly(
            new SettlementRecord("PAY-2026-0003", "ELC-1003", new BigDecimal("75.25"), "SETTLED"));
  }

  @Test
  void returnsEmptyListWhenOnlyHeaderIsPresent() {
    String csv = "paymentReference,billerReference,amount,status\n";

    List<SettlementRecord> records = parser.parse(csv);

    assertThat(records).isEmpty();
  }

  @Test
  void rejectsNullOrBlankCsvContent() {
    assertThatThrownBy(() -> parser.parse(null))
        .isInstanceOf(InvalidSettlementFileException.class);
    assertThatThrownBy(() -> parser.parse("   \n  "))
        .isInstanceOf(InvalidSettlementFileException.class);
  }

  @Test
  void rejectsMalformedRowWithMissingColumns() {
    String csv =
        """
        paymentReference,billerReference,amount,status
        PAY-2026-0001,ELC-1001,350.00
        """;

    assertThatThrownBy(() -> parser.parse(csv))
        .isInstanceOf(InvalidSettlementFileException.class);
  }

  @Test
  void rejectsNonNumericOrNegativeAmounts() {
      String nonNumeric = """
              paymentReference,billerReference,amount,status
              PAY-2026-0001,ELC-1001,abc,SETTLED
              """;
      String negative = """
              paymentReference,billerReference,amount,status
              PAY-2026-0001,ELC-1001,-10.00,SETTLED
              """;

      assertThatThrownBy(() -> parser.parse(nonNumeric))
              .isInstanceOf(InvalidSettlementFileException.class);
      assertThatThrownBy(() -> parser.parse(negative))
              .isInstanceOf(InvalidSettlementFileException.class);
  }
  
}
