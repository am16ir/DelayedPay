package com.DelayedPay.DelayedPay.billercatalog.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BillerCatalogTest {

    private static final Biller ELECTRO = new Biller("ELECTROCO", "ElectroCo", "ELECTRICITY", "v1", true);
    private static final Biller AQUA_OFF = new Biller("AQUACO", "AquaCo", "WATER", "v1", false);

    private final BillerCatalog catalog =
            new BillerCatalog(new InMemoryBillerRepository(List.of(ELECTRO, AQUA_OFF)));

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

    private record InMemoryBillerRepository(List<Biller> billers) implements BillerRepository {
        @Override
        public List<Biller> findAll() {
            return billers;
        }

        @Override
        public Optional<Biller> findByCode(String code) {
            return billers.stream().filter(b -> b.code().equals(code)).findFirst();
        }
    }
}