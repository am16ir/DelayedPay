package com.DelayedPay.DelayedPay.accounts.repository;

import com.DelayedPay.DelayedPay.accounts.domain.Customer;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {

  Optional<Customer> findByMobileNumber(String mobileNumber);

  Optional<Customer> findByNationalId(String nationalId);

  boolean existsByMobileNumber(String mobileNumber);

  boolean existsByNationalId(String nationalId);
}
