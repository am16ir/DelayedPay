package com.DelayedPay.DelayedPay.billinquiry.application;

import com.DelayedPay.DelayedPay.accounts.domain.User;
import com.DelayedPay.DelayedPay.accounts.repository.UserRepository;
import com.DelayedPay.DelayedPay.billercatalog.domain.Biller;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerCatalog;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerInputField;
import com.DelayedPay.DelayedPay.billerintegration.BillNotFoundException;
import com.DelayedPay.DelayedPay.billerintegration.BillerAdapterFactory;
import com.DelayedPay.DelayedPay.billinquiry.domain.BillInquiryQuote;
import com.DelayedPay.DelayedPay.billinquiry.domain.BillInquiryQuoteRepository;
import com.DelayedPay.DelayedPay.billinquiry.domain.BillNotPayableException;
import com.DelayedPay.DelayedPay.billinquiry.domain.BillerUnavailableException;
import com.DelayedPay.DelayedPay.fees.domain.FeeCalculation;
import com.DelayedPay.DelayedPay.fees.domain.FeeService;
import com.DelayedPay.DelayedPay.shared.UnauthorizedOperationException;
import com.DelayedPay.DelayedPay.shared.dto.BillInquiryResult;
import com.DelayedPay.DelayedPay.shared.interfaces.BillerAdapter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class BillInquiryService {

  public static final Duration QUOTE_TTL = Duration.ofMinutes(15);

  private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

  private final BillerCatalog catalog;
  private final BillerAdapterFactory adapterFactory;
  private final FeeService feeService;
  private final UserRepository userRepository;
  private final BillInquiryQuoteRepository quoteRepository;
  private final Clock clock;

  public BillInquiryService(
      BillerCatalog catalog,
      BillerAdapterFactory adapterFactory,
      FeeService feeService,
      UserRepository userRepository,
      BillInquiryQuoteRepository quoteRepository,
      Clock clock) {
    this.catalog = catalog;
    this.adapterFactory = adapterFactory;
    this.feeService = feeService;
    this.userRepository = userRepository;
    this.quoteRepository = quoteRepository;
    this.clock = clock;
  }

  // Not @Transactional: the biller call can take seconds and must not hold a DB connection.
  public BillInquiryQuote inquire(
      UUID userId, String billerCode, String billRef, BigDecimal requestedAmount) {
    if (userId == null) {
      throw new IllegalArgumentException("userId must not be null");
    }
    String code = normalizeBillerCode(billerCode);
    String ref = normalizeBillRef(billRef);

    Biller biller = catalog.getBiller(code);
    ensureAccountActive(userId);
    validateInputFields(catalog.getInputFields(code), ref);

    BillerAdapter adapter = adapterFactory.getAdapter(code);
    BillInquiryResult result = queryBiller(adapter, code, ref, requestedAmount);
    if (!result.isPayable()) {
      throw new BillNotPayableException(code, ref);
    }

    BigDecimal principal = normalizeAmount(result.dueAmount(), "Bill amount");
    FeeCalculation calculation =
        feeService.calculateFeeBreakdown(code, principal, LocalDate.now(clock.withZone(CAIRO)));
    BigDecimal fee = calculation.fee().setScale(2, RoundingMode.HALF_UP);
    BigDecimal total = principal.add(fee).setScale(2, RoundingMode.HALF_UP);

    Instant now = clock.instant();
    BillInquiryQuote quote =
        new BillInquiryQuote(
            UUID.randomUUID(),
            userId,
            code,
            biller.name(),
            ref,
            result.billerReference(),
            principal,
            fee,
            total,
            calculation.promoApplied(),
            now,
            now.plus(QUOTE_TTL));
    quoteRepository.save(quote);
    return quote;
  }

  private void ensureAccountActive(UUID userId) {
    Instant now = clock.instant();
    User user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new UnauthorizedOperationException("Account not found: " + userId));
    if (user.isBlocked(now)) {
      throw new UnauthorizedOperationException("Customer account is blocked");
    }
  }

  private static void validateInputFields(List<BillerInputField> fields, String billRef) {
    BillerInputField field =
        fields.stream()
            .filter(BillerInputField::required)
            .findFirst()
            .orElse(fields.isEmpty() ? null : fields.get(0));
    if (field == null) {
      return;
    }
    if (field.minLength() != null && billRef.length() < field.minLength()) {
      throw new IllegalArgumentException(
          "billRef must be at least " + field.minLength() + " characters for " + field.key());
    }
    if (field.maxLength() != null && billRef.length() > field.maxLength()) {
      throw new IllegalArgumentException(
          "billRef must be at most " + field.maxLength() + " characters for " + field.key());
    }
    if (field.pattern() != null
        && !field.pattern().isBlank()
        && !Pattern.compile(field.pattern()).matcher(billRef).matches()) {
      throw new IllegalArgumentException(
          "billRef does not match the required format for " + field.key());
    }
    if ("NUMBER".equalsIgnoreCase(field.dataType()) && !billRef.matches("\\d+")) {
      throw new IllegalArgumentException("billRef must be numeric for " + field.key());
    }
  }

  private static BillInquiryResult queryBiller(
      BillerAdapter adapter, String billerCode, String billRef, BigDecimal requestedAmount) {
    BillInquiryResult result;
    try {
      result = adapter.inquire(billRef);
    } catch (UnsupportedOperationException e) {
      return manualInquiry(billerCode, billRef, requestedAmount);
    } catch (BillNotFoundException e) {
      throw e; // a normal biller answer, not an outage
    } catch (RuntimeException e) {
      throw new BillerUnavailableException(billerCode, e);
    }
    if (result == null) {
      throw new BillerUnavailableException(billerCode, null);
    }
    return result;
  }

  private static BillInquiryResult manualInquiry(
      String billerCode, String billRef, BigDecimal requestedAmount) {
    if (requestedAmount == null) {
      throw new IllegalArgumentException(
          "amount is required for billers that do not support inquiry");
    }
    BigDecimal amount = normalizeAmount(requestedAmount, "amount");
    if (amount.signum() <= 0) {
      throw new IllegalArgumentException("amount must be positive");
    }
    return new BillInquiryResult(billerCode, billRef, amount, null, true);
  }

  private static String normalizeBillerCode(String billerCode) {
    if (billerCode == null || billerCode.isBlank()) {
      throw new IllegalArgumentException("billerCode must not be blank");
    }
    return billerCode.trim().toUpperCase(Locale.ROOT);
  }

  private static String normalizeBillRef(String billRef) {
    if (billRef == null || billRef.isBlank() || billRef.length() > 100) {
      throw new IllegalArgumentException("billRef must be non-blank and at most 100 characters");
    }
    return billRef.trim();
  }

  private static BigDecimal normalizeAmount(BigDecimal amount, String field) {
    if (amount == null) {
      throw new IllegalArgumentException(field + " must not be null");
    }
    if (amount.signum() < 0) {
      throw new IllegalArgumentException(field + " must not be negative");
    }
    try {
      return amount.setScale(2, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException e) {
      throw new IllegalArgumentException(field + " must have at most 2 decimal places");
    }
  }
}
