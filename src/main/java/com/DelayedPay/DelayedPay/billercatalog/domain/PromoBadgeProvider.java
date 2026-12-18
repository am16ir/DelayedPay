package com.DelayedPay.DelayedPay.billercatalog.domain;

public interface PromoBadgeProvider {
  boolean isPromoActive(String billerCode);
}
