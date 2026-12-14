package com.DelayedPay.DelayedPay.accounts.repository;

import com.DelayedPay.DelayedPay.accounts.domain.PosTerminal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PosTerminalRepository extends JpaRepository<PosTerminal, UUID> {

  Optional<PosTerminal> findByTerminalId(UUID terminalId);

  Optional<PosTerminal> findBySerialNumber(String serialNumber);

  List<PosTerminal> findByAgentId(UUID agentId);
}
