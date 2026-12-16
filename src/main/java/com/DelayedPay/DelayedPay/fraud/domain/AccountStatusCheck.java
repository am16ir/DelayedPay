package com.DelayedPay.DelayedPay.fraud.domain;

import com.DelayedPay.DelayedPay.shared.interfaces.PaymentCheck;
import com.DelayedPay.DelayedPay.shared.dto.PaymentCheckContext;
import com.DelayedPay.DelayedPay.shared.errors.RejectReason;


public class AccountStatusCheck implements PaymentCheck {

    private final AccountStatusLookup accounts;

    public AccountStatusCheck(AccountStatusLookup accounts) {
        this.accounts = accounts;
    }

    @Override
    public RejectReason check(PaymentCheckContext context) {
        return accounts.isBlocked(context.userId()) ? RejectReason.ACCOUNT_BLOCKED : null;
    }
}