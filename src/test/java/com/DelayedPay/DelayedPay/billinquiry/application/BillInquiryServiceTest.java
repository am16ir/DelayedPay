package com.DelayedPay.DelayedPay.billinquiry.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.DelayedPay.DelayedPay.accounts.domain.User;
import com.DelayedPay.DelayedPay.accounts.repository.UserRepository;
import com.DelayedPay.DelayedPay.billercatalog.domain.Biller;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerCatalog;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerDisabledException;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerInputField;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerRepository;
import com.DelayedPay.DelayedPay.billerintegration.BillNotFoundException;
import com.DelayedPay.DelayedPay.billerintegration.BillerAdapterFactory;
import com.DelayedPay.DelayedPay.billinquiry.domain.BillInquiryQuote;
import com.DelayedPay.DelayedPay.billinquiry.domain.BillInquiryQuoteRepository;
import com.DelayedPay.DelayedPay.billinquiry.domain.BillNotPayableException;
import com.DelayedPay.DelayedPay.fees.domain.BillerFeeTypeLookup;
import com.DelayedPay.DelayedPay.fees.domain.FeeConfig;
import com.DelayedPay.DelayedPay.fees.domain.FeeService;
import com.DelayedPay.DelayedPay.fees.domain.FeeType;
import com.DelayedPay.DelayedPay.shared.UnauthorizedOperationException;
import com.DelayedPay.DelayedPay.shared.dto.BillInquiryResult;
import com.DelayedPay.DelayedPay.shared.interfaces.BillerAdapter;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BillInquiryServiceTest {

  private static final UUID USER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-18T10:00:00Z"), ZoneId.of("Africa/Cairo"));
  private static final LocalDate PROMO_START = LocalDate.of(2026, 12, 1);
  private static final LocalDate PROMO_END = LocalDate.of(2026, 12, 31);

  private static final Biller ELECTROCO =
      new Biller("ELECTROCO", "ElectroCo", "ELECTRICITY", "v1", true);
  private static final Biller AQUACO_OFF = new Biller("AQUACO", "AquaCo", "WATER", "v1", false);
  private static final Biller TOPUPNET = new Biller("TOPUPNET", "TopUpNet", "MOBILE", "v1", true);

  private static final List<BillerInputField> ELECTRO_FIELDS =
      List.of(
          new BillerInputField(
              "meterNumber", "Meter number", "NUMBER", "^[0-9]{6,12}$", 6, 12, true));
  private static final List<BillerInputField> TOPUP_FIELDS =
      List.of(
          new BillerInputField(
              "phoneNumber", "Phone number", "NUMBER", "^01[0-9]{9}$", 11, 11, true));

  private final BillerAdapter electroAdapter = mock(BillerAdapter.class);
  private final BillerAdapter topUpAdapter = mock(BillerAdapter.class);
  private final UserRepository userRepository = mock(UserRepository.class);
  private final List<BillInquiryQuote> savedQuotes = new ArrayList<>();
  private final BillInquiryQuoteRepository quoteRepository = savedQuotes::add;
  private BillInquiryService service;

  @BeforeEach
  void setUp() {
    BillerRepository repository =
        new InMemoryBillerRepository(
            List.of(
                new Entry(ELECTROCO, "FIXED", ELECTRO_FIELDS),
                new Entry(AQUACO_OFF, "FIXED", List.of()),
                new Entry(TOPUPNET, "PERCENTAGE", TOPUP_FIELDS)));
    BillerCatalog catalog = new BillerCatalog(repository);
    BillerAdapterFactory adapterFactory = mock(BillerAdapterFactory.class);
    when(adapterFactory.getAdapter("ELECTROCO")).thenReturn(electroAdapter);
    when(adapterFactory.getAdapter("TOPUPNET")).thenReturn(topUpAdapter);
    when(userRepository.findById(USER_ID))
        .thenReturn(
            Optional.of(
                new User(USER_ID, "Ramy Zaher", "hash", Instant.parse("2026-01-01T00:00:00Z"))));

    service =
        new BillInquiryService(
            catalog, adapterFactory, feeService(null), userRepository, quoteRepository, CLOCK);
  }

  @Test
  void createsPersistedQuoteWithFeeBreakdownAndExpiry() {
    when(electroAdapter.inquire("100123"))
        .thenReturn(
            new BillInquiryResult("ELECTROCO", "100123", new BigDecimal("250.00"), "MTR-1", true));

    BillInquiryQuote quote = service.inquire(USER_ID, "electroco", "100123", null);

    assertEquals("ELECTROCO", quote.billerCode());
    assertEquals("ElectroCo", quote.billerName());
    assertEquals("100123", quote.billRef());
    assertEquals("MTR-1", quote.billerReference());
    assertEquals(new BigDecimal("250.00"), quote.principalAmount());
    assertEquals(new BigDecimal("2.50"), quote.serviceFee());
    assertEquals(new BigDecimal("252.50"), quote.totalAmount());
    assertFalse(quote.promoApplied());
    assertEquals(Instant.parse("2026-12-18T10:00:00Z"), quote.createdAt());
    assertEquals(Instant.parse("2026-12-18T10:15:00Z"), quote.expiresAt());
    assertEquals(List.of(quote), savedQuotes);
  }

  @Test
  void appliesZeroFeeAndPromoFlagDuringActivePromo() {
    BillerRepository repository =
        new InMemoryBillerRepository(List.of(new Entry(ELECTROCO, "FIXED", ELECTRO_FIELDS)));
    BillerAdapterFactory adapterFactory = mock(BillerAdapterFactory.class);
    when(adapterFactory.getAdapter("ELECTROCO")).thenReturn(electroAdapter);
    when(electroAdapter.inquire("100123"))
        .thenReturn(
            new BillInquiryResult("ELECTROCO", "100123", new BigDecimal("250.00"), "MTR-1", true));
    service =
        new BillInquiryService(
            new BillerCatalog(repository),
            adapterFactory,
            feeService(new Promo("ELECTROCO", PROMO_START, PROMO_END)),
            userRepository,
            quoteRepository,
            CLOCK);

    BillInquiryQuote quote = service.inquire(USER_ID, "ELECTROCO", "100123", null);

    assertTrue(quote.promoApplied());
    assertEquals(new BigDecimal("0.00"), quote.serviceFee());
    assertEquals(new BigDecimal("250.00"), quote.totalAmount());
  }

  @Test
  void rejectsMalformedBillRefBeforeCallingBiller() {
    assertThrows(
        IllegalArgumentException.class, () -> service.inquire(USER_ID, "ELECTROCO", "abc", null));
    verifyNoInteractions(electroAdapter);
    assertTrue(savedQuotes.isEmpty());
  }

  @Test
  void rejectsBillRefOutsideSchemaLength() {
    assertThrows(
        IllegalArgumentException.class, () -> service.inquire(USER_ID, "ELECTROCO", "12345", null));
    verifyNoInteractions(electroAdapter);
  }

  @Test
  void rejectsDisabledBiller() {
    assertThrows(
        BillerDisabledException.class, () -> service.inquire(USER_ID, "AQUACO", "123456", null));
    verifyNoInteractions(electroAdapter);
  }

  @Test
  void rejectsBlockedAccount() {
    when(userRepository.findById(USER_ID))
        .thenReturn(
            Optional.of(
                new User(
                    USER_ID,
                    "Ramy Zaher",
                    "hash",
                    true,
                    null,
                    Instant.parse("2026-01-01T00:00:00Z"))));

    assertThrows(
        UnauthorizedOperationException.class,
        () -> service.inquire(USER_ID, "ELECTROCO", "100123", null));
    verifyNoInteractions(electroAdapter);
    verify(electroAdapter, never()).inquire(anyString());
  }

  @Test
  void rejectsBillThatIsNotPayable() {
    when(electroAdapter.inquire("100123"))
        .thenReturn(
            new BillInquiryResult("ELECTROCO", "100123", new BigDecimal("250.00"), "MTR-1", false));

    assertThrows(
        BillNotPayableException.class, () -> service.inquire(USER_ID, "ELECTROCO", "100123", null));
    assertTrue(savedQuotes.isEmpty());
  }

  @Test
  void propagatesBillNotFound() {
    when(electroAdapter.inquire("999999"))
        .thenThrow(new BillNotFoundException("ELECTROCO", "999999", "not found"));

    assertThrows(
        BillNotFoundException.class, () -> service.inquire(USER_ID, "ELECTROCO", "999999", null));
    assertTrue(savedQuotes.isEmpty());
  }

  @Test
  void requiresAmountWhenBillerDoesNotSupportInquiry() {
    when(topUpAdapter.inquire("01012345678"))
        .thenThrow(new UnsupportedOperationException("TopUpNet does not support inquiry"));

    assertThrows(
        IllegalArgumentException.class,
        () -> service.inquire(USER_ID, "TOPUPNET", "01012345678", null));
    assertTrue(savedQuotes.isEmpty());
  }

  @Test
  void usesRequestedAmountForTopUpBillerWithoutInquirySupport() {
    when(topUpAdapter.inquire("01012345678"))
        .thenThrow(new UnsupportedOperationException("TopUpNet does not support inquiry"));
    BillerRepository repository =
        new InMemoryBillerRepository(List.of(new Entry(TOPUPNET, "PERCENTAGE", TOPUP_FIELDS)));
    BillerAdapterFactory adapterFactory = mock(BillerAdapterFactory.class);
    when(adapterFactory.getAdapter("TOPUPNET")).thenReturn(topUpAdapter);
    FeeService percentageFees =
        new FeeService(
            () ->
                configWithPromo(null, null, null, new BigDecimal("0.015"), new BigDecimal("1.00")),
            feeTypes());
    service =
        new BillInquiryService(
            new BillerCatalog(repository),
            adapterFactory,
            percentageFees,
            userRepository,
            quoteRepository,
            CLOCK);

    BillInquiryQuote quote =
        service.inquire(USER_ID, "TOPUPNET", "01012345678", new BigDecimal("50.00"));

    assertEquals(new BigDecimal("50.00"), quote.principalAmount());
    assertEquals(new BigDecimal("1.00"), quote.serviceFee());
    assertEquals(new BigDecimal("51.00"), quote.totalAmount());
    assertNull(quote.billerReference());
    assertFalse(quote.promoApplied());
  }

  @Test
  void rejectsNegativeRequestedTopUpAmount() {
    when(topUpAdapter.inquire("01012345678"))
        .thenThrow(new UnsupportedOperationException("TopUpNet does not support inquiry"));

    assertThrows(
        IllegalArgumentException.class,
        () -> service.inquire(USER_ID, "TOPUPNET", "01012345678", new BigDecimal("-5.00")));
  }

  private static FeeService feeService(Promo promo) {
    return new FeeService(
        () ->
            configWithPromo(
                promo == null ? null : promo.billerCode(),
                promo == null ? null : promo.start(),
                promo == null ? null : promo.end(),
                new BigDecimal("0.015"),
                new BigDecimal("1.00")),
        feeTypes());
  }

  private static FeeConfig configWithPromo(
      String promoBiller,
      LocalDate promoStart,
      LocalDate promoEnd,
      BigDecimal percentageRate,
      BigDecimal minPercentageFee) {
    return new FeeConfig(
        new BigDecimal("2.50"),
        percentageRate,
        minPercentageFee,
        new BigDecimal("200.00"),
        new BigDecimal("2.00"),
        new BigDecimal("4.00"),
        promoBiller,
        promoStart,
        promoEnd,
        new BigDecimal("0.40"));
  }

  private static BillerFeeTypeLookup feeTypes() {
    return code ->
        switch (code) {
          case "ELECTROCO", "AQUACO" -> FeeType.FIXED;
          case "TOPUPNET" -> FeeType.PERCENTAGE;
          default -> throw new IllegalArgumentException("Unknown biller: " + code);
        };
  }

  private record Promo(String billerCode, LocalDate start, LocalDate end) {}

  private record Entry(Biller biller, String feeType, List<BillerInputField> fields) {}

  private static class InMemoryBillerRepository implements BillerRepository {
    private final List<Entry> entries;

    InMemoryBillerRepository(List<Entry> entries) {
      this.entries = List.copyOf(entries);
    }

    @Override
    public List<Biller> findAll() {
      return entries.stream().map(Entry::biller).toList();
    }

    @Override
    public Optional<Biller> findByCode(String code) {
      return entries.stream()
          .map(Entry::biller)
          .filter(biller -> biller.code().equals(code))
          .findFirst();
    }

    @Override
    public List<BillerInputField> findInputFields(String code) {
      return entries.stream()
          .filter(entry -> entry.biller().code().equals(code))
          .findFirst()
          .map(Entry::fields)
          .orElse(List.of());
    }

    @Override
    public void insert(Biller biller, String feeType) {
      throw new UnsupportedOperationException("Not needed in this test");
    }

    @Override
    public void update(Biller biller) {
      throw new UnsupportedOperationException("Not needed in this test");
    }
  }
}
