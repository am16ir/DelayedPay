package com.DelayedPay.DelayedPay.billerintegration;

import com.DelayedPay.DelayedPay.shared.interfaces.BillerAdapter;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class BillerAdapterFactory {

  private final Map<String, BillerAdapter> adapters;

  public BillerAdapterFactory(Map<String, BillerAdapter> adapterBeans) {
    this.adapters =
        adapterBeans.entrySet().stream()
            .collect(
                Collectors.toUnmodifiableMap(
                    entry -> entry.getKey().trim().toUpperCase(Locale.ROOT), Map.Entry::getValue));
  }

  public BillerAdapter getAdapter(String billerCode) {
    if (billerCode == null || billerCode.isBlank()) {
      throw new IllegalArgumentException("Biller code must not be blank");
    }

    String normalized = billerCode.trim().toUpperCase(Locale.ROOT);
    BillerAdapter adapter = adapters.get(normalized);
    if (adapter == null) {
      throw new IllegalArgumentException("Unsupported biller code: " + billerCode);
    }

    return adapter;
  }

  public Set<String> getSupportedBillerCodes() {
    return adapters.keySet();
  }
}
