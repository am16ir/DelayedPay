package com.DelayedPay.DelayedPay.billercatalog.api;

import com.DelayedPay.DelayedPay.billercatalog.domain.Biller;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerCatalog;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerDisabledException;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerNotFoundException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerInputField;

@RestController
@RequestMapping("/api/billers")
public class BillerController {

    private final BillerCatalog catalog;

    public BillerController(BillerCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public List<Biller> listActiveBillers() {
        return catalog.getActiveBillers();
    }

    @GetMapping("/{code}")
    public Biller getBiller(@PathVariable String code) {
        return catalog.getBiller(code.toUpperCase());
    }

    @ExceptionHandler(BillerNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String notFound(BillerNotFoundException e) {
        return e.getMessage();
    }

    @ExceptionHandler(BillerDisabledException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public String disabled(BillerDisabledException e) {
        return e.getMessage();
    }

    @GetMapping("/{code}/fields")
    public List<BillerInputField> getInputFields(@PathVariable String code) {
        return catalog.getInputFields(code.toUpperCase());
    }
}