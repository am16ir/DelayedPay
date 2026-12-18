package com.DelayedPay.DelayedPay.reconciliation.service;

import com.DelayedPay.DelayedPay.reconciliation.domain.InvalidSettlementFileException;
import com.DelayedPay.DelayedPay.reconciliation.domain.SettlementRecord;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class SettlementCsvParser {

  private static final List<String> EXPECTED_HEADERS =
      List.of("paymentReference", "billerReference", "amount", "status");
  private static final Set<String> SUPPORTED_STATUSES = Set.of("SETTLED", "FAILED");

  public List<SettlementRecord> parse(String csvContent) {
    if (csvContent == null) {
      throw new InvalidSettlementFileException("Settlement CSV content must not be null");
    }

    String sanitized = csvContent.startsWith("\uFEFF") ? csvContent.substring(1) : csvContent;
    if (sanitized.isBlank()) {
      throw new InvalidSettlementFileException("Settlement CSV content must not be blank");
    }

    String[] lines = sanitized.split("\\r?\\n");
    boolean headerValidated = false;
    List<SettlementRecord> records = new ArrayList<>();
    Set<String> seenReferences = new HashSet<>();

    for (int i = 0; i < lines.length; i++) {
      String line = lines[i];
      if (line.trim().isEmpty()) {
        continue;
      }

      int lineNumber = i + 1;
      if (!headerValidated) {
        validateHeader(line, lineNumber);
        headerValidated = true;
        continue;
      }

      SettlementRecord record = parseRow(line, lineNumber);
      if (!seenReferences.add(record.paymentReference())) {
        throw new InvalidSettlementFileException(
            "Duplicate paymentReference at line " + lineNumber + ": " + record.paymentReference());
      }
      records.add(record);
    }

    return List.copyOf(records);
  }

  private void validateHeader(String line, int lineNumber) {
    String[] columns = line.split(",", -1);
    if (columns.length != EXPECTED_HEADERS.size()) {
      throw new InvalidSettlementFileException(
          "Invalid header at line " + lineNumber + ": expected 4 columns");
    }

    for (int i = 0; i < EXPECTED_HEADERS.size(); i++) {
      if (!EXPECTED_HEADERS.get(i).equalsIgnoreCase(columns[i].trim())) {
        throw new InvalidSettlementFileException(
            "Invalid header column at line "
                + lineNumber
                + ": expected '"
                + EXPECTED_HEADERS.get(i)
                + "'");
      }
    }
  }

  private SettlementRecord parseRow(String line, int lineNumber) {
    String[] columns = line.split(",", -1);
    if (columns.length != EXPECTED_HEADERS.size()) {
      throw new InvalidSettlementFileException(
          "Malformed row at line " + lineNumber + ": expected 4 columns");
    }

    String paymentReference = columns[0].trim();
    String billerReference = columns[1].trim();
    String amountText = columns[2].trim();
    String statusText = columns[3].trim();

    if (paymentReference.isEmpty()
        || billerReference.isEmpty()
        || amountText.isEmpty()
        || statusText.isEmpty()) {
      throw new InvalidSettlementFileException("Blank required field at line " + lineNumber);
    }

    BigDecimal amount;
    try {
      amount = new BigDecimal(amountText);
    } catch (NumberFormatException e) {
      throw new InvalidSettlementFileException(
          "Invalid numeric amount at line " + lineNumber + ": " + amountText, e);
    }

    if (amount.compareTo(BigDecimal.ZERO) <= 0) {
      throw new InvalidSettlementFileException(
          "Amount must be greater than zero at line " + lineNumber + ": " + amountText);
    }

    if (amount.stripTrailingZeros().scale() > 2) {
      throw new InvalidSettlementFileException(
          "Amount must have at most 2 decimal places at line " + lineNumber + ": " + amountText);
    }

    String normalizedStatus = statusText.toUpperCase(Locale.ROOT);
    if (!SUPPORTED_STATUSES.contains(normalizedStatus)) {
      throw new InvalidSettlementFileException(
          "Unsupported status at line " + lineNumber + ": " + statusText);
    }

    return new SettlementRecord(paymentReference, billerReference, amount, normalizedStatus);
  }
}
