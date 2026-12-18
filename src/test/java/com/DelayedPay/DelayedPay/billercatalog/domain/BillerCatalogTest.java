package com.DelayedPay.DelayedPay.billercatalog.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BillerCatalogTest {

  private static final Biller ELECTRO =
          new Biller("ELECTROCO", "ElectroCo", "ELECTRICITY", "v1", true);
  private static final Biller AQUA_OFF = new Biller("AQUACO", "AquaCo", "WATER", "v1", false);

  private InMemoryBillerRepository repository;
  private BillerCatalog catalog;

  @BeforeEach
  void setUp() {
    repository = new InMemoryBillerRepository(List.of(ELECTRO, AQUA_OFF));
    catalog = new BillerCatalog(repository);
  }

  @Test
  void listsOnlyActiveBillers() {
    assertEquals(List.of(ELECTRO), catalog.getActiveBillers());
  }

  @Test
  void returnsAnActiveBillerByCode() {
    assertEquals(ELECTRO, catalog.getBiller("ELECTROCO"));
  }

  @Test
  void unknownCodeThrows() {
    assertThrows(BillerNotFoundException.class, () -> catalog.getBiller("NOPE"));
  }

  @Test
  void disabledBillerIsRefused() {
    assertThrows(BillerDisabledException.class, () -> catalog.getBiller("AQUACO"));
  }

  @Test
  void inputFieldsOfDisabledBillerAreRefused() {
    assertThrows(BillerDisabledException.class, () -> catalog.getInputFields("AQUACO"));
  }

  @Test
  void addsANewBiller() {
    Biller netco = new Biller("NETCO", "NetCo", "INTERNET", "v1", true);

    catalog.addBiller(netco, "TIERED");

    assertTrue(catalog.getActiveBillers().contains(netco));
  }

  @Test
  void duplicateCodeIsRefused() {
    assertThrows(BillerAlreadyExistsException.class, () -> catalog.addBiller(ELECTRO, "FIXED"));
  }

  @Test
  void invalidFeeTypeIsRefused() {
    Biller b = new Biller("NEW", "New", "X", "v1", true);
    assertThrows(IllegalArgumentException.class, () -> catalog.addBiller(b, "BOGUS"));
  }

  @Test
  void editKeepsActiveFlag() {
    Biller edited = catalog.editBiller("ELECTROCO", "ElectroCo v2", "ELECTRICITY", "v2");

    assertEquals("v2", edited.apiVersion());
    assertTrue(edited.active());
  }

  @Test
  void editingUnknownBillerThrows() {
    assertThrows(
            BillerNotFoundException.class, () -> catalog.editBiller("NOPE", "n", "c", "v1"));
  }

  @Test
  void disabledBillerDisappearsFromTheList() {
    catalog.setActive("ELECTROCO", false);

    assertTrue(catalog.getActiveBillers().isEmpty());
  }

  @Test
  void disabledBillerCanBeEnabledAgain() {
    catalog.setActive("AQUACO", true);

    assertEquals("AQUACO", catalog.getBiller("AQUACO").code());
  }

  private static class InMemoryBillerRepository implements BillerRepository {
    private final List<Biller> billers;

    InMemoryBillerRepository(List<Biller> initial) {
      this.billers = new ArrayList<>(initial);
    }

    @Override
    public List<Biller> findAll() {
      return List.copyOf(billers);
    }

    @Override
    public Optional<Biller> findByCode(String code) {
      return billers.stream().filter(b -> b.code().equals(code)).findFirst();
    }

    @Override
    public List<BillerInputField> findInputFields(String code) {
      return List.of();
    }

    @Override
    public void insert(Biller biller, String feeType) {
      billers.add(biller);
    }

    @Override
    public void update(Biller biller) {
      billers.removeIf(b -> b.code().equals(biller.code()));
      billers.add(biller);
    }
  }
}