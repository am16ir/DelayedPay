package com.DelayedPay.DelayedPay.billerintegration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.DelayedPay.DelayedPay.shared.dto.BillInquiryResult;
import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentRequest;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import com.DelayedPay.DelayedPay.shared.interfaces.BillerAdapter;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class BillerAdapterFactoryTest {

  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner().withUserConfiguration(BillerAdapterFactory.class);

  @Test
  void hardCase8_addingNewBillerAdapter_resolvesAutomaticallyWithoutModifyingFactory() {
    contextRunner
        .withUserConfiguration(ExistingBillerConfig.class, NetCoPluginConfig.class)
        .run(context -> {
          BillerAdapterFactory factory = context.getBean(BillerAdapterFactory.class);

          assertThat(factory.getSupportedBillerCodes()).contains("ELECTROCO", "NETCO");

          BillerAdapter netCo = factory.getAdapter("NETCO");
          BillInquiryResult inquiry = netCo.inquire("NET-1001");
          BillerPaymentResponse payment =
              netCo.submit(
                  new BillerPaymentRequest(
                      "PAY-NET-1", "NETCO", "NET-1001", new BigDecimal("120.00"), null));

          assertThat(inquiry.billerCode()).isEqualTo("NETCO");
          assertThat(inquiry.isPayable()).isTrue();
          assertThat(payment.status()).isEqualTo("COMPLETED");
          assertThat(payment.billerReference()).isEqualTo("NET-TX-1");
        });
  }

  @Test
  void getAdapter_isCaseInsensitiveAndTrimsWhitespace() {
    contextRunner
        .withUserConfiguration(NetCoPluginConfig.class)
        .run(context -> {
          BillerAdapterFactory factory = context.getBean(BillerAdapterFactory.class);
          assertThat(factory.getAdapter("  netco  ")).isNotNull();
        });
  }

  @Test
  void getAdapter_whenUnknownOrBlank_throwsIllegalArgumentException() {
    contextRunner
        .withUserConfiguration(ExistingBillerConfig.class)
        .run(context -> {
          BillerAdapterFactory factory = context.getBean(BillerAdapterFactory.class);

          assertThatThrownBy(() -> factory.getAdapter("UNKNOWN"))
              .isInstanceOf(IllegalArgumentException.class)
              .hasMessageContaining("UNKNOWN");
          assertThatThrownBy(() -> factory.getAdapter("   "))
              .isInstanceOf(IllegalArgumentException.class);
          assertThatThrownBy(() -> factory.getAdapter(null))
              .isInstanceOf(IllegalArgumentException.class);
        });
  }

  @Configuration
  static class ExistingBillerConfig {
    @Bean("ELECTROCO")
    BillerAdapter electroCoStub() {
      return new StubBillerAdapter("ELECTROCO", "ELC-TX-1");
    }
  }

  @Configuration
  static class NetCoPluginConfig {
    @Bean("NETCO")
    BillerAdapter netCoStub() {
      return new StubBillerAdapter("NETCO", "NET-TX-1");
    }
  }

  static class StubBillerAdapter implements BillerAdapter {
    private final String code;
    private final String txRef;

    StubBillerAdapter(String code, String txRef) {
      this.code = code;
      this.txRef = txRef;
    }

    @Override
    public BillInquiryResult inquire(String billRef) {
      return new BillInquiryResult(code, billRef, new BigDecimal("120.00"), null, true);
    }

    @Override
    public BillerPaymentResponse submit(BillerPaymentRequest request) {
      return new BillerPaymentResponse("COMPLETED", txRef, null, null);
    }

    @Override
    public BillerPaymentResponse checkStatus(String paymentReference) {
      return new BillerPaymentResponse("COMPLETED", txRef, null, null);
    }

    @Override
    public BillerPaymentResponse handleCallback(BillerCallbackPayload payload) {
      throw new UnsupportedOperationException(code + " does not use callbacks");
    }
  }
}
