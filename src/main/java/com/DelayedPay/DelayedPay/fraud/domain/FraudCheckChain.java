package com.DelayedPay.DelayedPay.fraud.domain;

import com.DelayedPay.DelayedPay.shared.dto.PaymentCheckContext;
import com.DelayedPay.DelayedPay.shared.errors.RejectReason;
import com.DelayedPay.DelayedPay.shared.interfaces.PaymentCheck;


import java.util.List;
import java.util.Optional;

public class FraudCheckChain {

    private final List<PaymentCheck> checks; // order = execution order

    public FraudCheckChain(List<PaymentCheck> checks) {
        this.checks = List.copyOf(checks);
    }

    public Optional<RejectReason> runChecks(PaymentCheckContext context) {
        for (PaymentCheck check : checks) {
            RejectReason reason = check.check(context);
            if (reason != null) {
                return Optional.of(reason); // first failure wins, later checks never run
            }
        }
        return Optional.empty();
    }
}