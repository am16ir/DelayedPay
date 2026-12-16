package com.DelayedPay.DelayedPay.fraud.domain;
public interface AccountStatusLookup {
    boolean isBlocked(String userId);
}