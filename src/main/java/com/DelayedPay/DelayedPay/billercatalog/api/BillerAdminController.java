package com.DelayedPay.DelayedPay.billercatalog.api;

import com.DelayedPay.DelayedPay.billercatalog.application.BillerAdminService;
import com.DelayedPay.DelayedPay.billercatalog.domain.Biller;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerAlreadyExistsException;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/billers")
public class BillerAdminController {

    public record CreateBillerRequest(
            String code, String name, String category, String apiVersion, String feeType) {}

    public record EditBillerRequest(String name, String category, String apiVersion) {}

    private final BillerAdminService service;

    public BillerAdminController(BillerAdminService service) {
        this.service = service;
    }

    // TODO: replace X-Actor-Id with the authenticated principal once security is wired.
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Biller add(
            @RequestHeader("X-Actor-Id") String actorId, @RequestBody CreateBillerRequest r) {
        String code = r.code() == null ? null : r.code().trim().toUpperCase();
        Biller biller = new Biller(code, r.name(), r.category(), r.apiVersion(), true);
        return service.add(actorId, biller, r.feeType());
    }

    @PutMapping("/{code}")
    public Biller edit(
            @RequestHeader("X-Actor-Id") String actorId,
            @PathVariable String code,
            @RequestBody EditBillerRequest r) {
        return service.edit(actorId, code.toUpperCase(), r.name(), r.category(), r.apiVersion());
    }

    @PostMapping("/{code}/disable")
    public Biller disable(
            @RequestHeader("X-Actor-Id") String actorId, @PathVariable String code) {
        return service.setActive(actorId, code.toUpperCase(), false);
    }

    @PostMapping("/{code}/enable")
    public Biller enable(@RequestHeader("X-Actor-Id") String actorId, @PathVariable String code) {
        return service.setActive(actorId, code.toUpperCase(), true);
    }

    @ExceptionHandler(BillerNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String notFound(BillerNotFoundException e) {
        return e.getMessage();
    }

    @ExceptionHandler(BillerAlreadyExistsException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public String exists(BillerAlreadyExistsException e) {
        return e.getMessage();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public String badRequest(IllegalArgumentException e) {
        return e.getMessage();
    }
}