package com.DelayedPay.DelayedPay.billercatalog.domain;

import java.util.List;
import java.util.Set;

public class BillerCatalog {
  private static final Set<String> FEE_TYPES = Set.of("FIXED", "PERCENTAGE", "TIERED");

  private final BillerRepository repository;
  private final PromoBadgeProvider promoBadgeProvider;

  public BillerCatalog(BillerRepository repository) {
    this(repository, billerCode -> false);
  }

  public BillerCatalog(BillerRepository repository, PromoBadgeProvider promoBadgeProvider) {
    this.repository = repository;
    this.promoBadgeProvider = promoBadgeProvider;
  }

  public List<Biller> getActiveBillers() {
    return repository.findAll().stream().filter(Biller::active).toList();
  }

  public List<Biller> getAllBillers() {
    return repository.findAll();
  }

  public List<BillerView> getActiveBillerCatalog() {
    return getActiveBillers().stream().map(this::toView).toList();
  }

  public BillerView getBillerView(String code) {
    return toView(getBiller(code));
  }

  public Biller getBiller(String code) {
    Biller biller =
        repository.findByCode(code).orElseThrow(() -> new BillerNotFoundException(code));
    if (!biller.active()) {
      throw new BillerDisabledException(code);
    }
    return biller;
  }

  public List<BillerInputField> getInputFields(String code) {
    getBiller(code);
    return repository.findInputFields(code);
  }

  public Biller addBiller(Biller biller, String feeType) {
    requireText(biller.code(), "code");
    requireText(biller.name(), "name");
    requireText(biller.category(), "category");
    requireText(biller.apiVersion(), "apiVersion");
    if (feeType == null || !FEE_TYPES.contains(feeType)) {
      throw new IllegalArgumentException("feeType must be one of " + FEE_TYPES);
    }
    if (repository.findByCode(biller.code()).isPresent()) {
      throw new BillerAlreadyExistsException(biller.code());
    }
    repository.insert(biller, feeType);
    return biller;
  }

  public Biller editBiller(String code, String name, String category, String apiVersion) {
    requireText(name, "name");
    requireText(category, "category");
    requireText(apiVersion, "apiVersion");
    Biller existing = findExisting(code);
    Biller updated = new Biller(code, name, category, apiVersion, existing.active());
    repository.update(updated);
    return updated;
  }

  public Biller setActive(String code, boolean active) {
    Biller existing = findExisting(code);
    Biller updated =
        new Biller(code, existing.name(), existing.category(), existing.apiVersion(), active);
    repository.update(updated);
    return updated;
  }

  private BillerView toView(Biller biller) {
    return new BillerView(
        biller.code(),
        biller.name(),
        biller.category(),
        biller.apiVersion(),
        biller.active(),
        promoBadgeProvider.isPromoActive(biller.code()),
        repository.findInputFields(biller.code()));
  }

  private Biller findExisting(String code) {
    return repository.findByCode(code).orElseThrow(() -> new BillerNotFoundException(code));
  }

  private static void requireText(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " must not be blank");
    }
  }
}
