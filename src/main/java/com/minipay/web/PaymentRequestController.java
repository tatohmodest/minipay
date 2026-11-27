package com.minipay.web;

import com.minipay.security.CurrentUser;
import com.minipay.service.PaymentRequestService;
import com.minipay.web.dto.RequestDtos.CreateRequest;
import com.minipay.web.dto.RequestDtos.PinBody;
import com.minipay.web.dto.RequestDtos.RequestResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** "Receive": ask someone for money; they pay with their PIN or decline. */
@RestController
@RequestMapping("/api/requests")
public class PaymentRequestController {

    private final PaymentRequestService requests;

    public PaymentRequestController(PaymentRequestService requests) {
        this.requests = requests;
    }

    @GetMapping
    public List<RequestResponse> list(@AuthenticationPrincipal Jwt jwt) {
        UUID me = CurrentUser.id(jwt);
        return requests.list(me).stream().map(v -> RequestResponse.from(v, me)).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RequestResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateRequest r) {
        UUID me = CurrentUser.id(jwt);
        return RequestResponse.from(requests.create(me, r.from(), r.amount(), r.note()), me);
    }

    @PostMapping("/{id}/pay")
    public RequestResponse pay(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody PinBody body) {
        UUID me = CurrentUser.id(jwt);
        return RequestResponse.from(requests.pay(me, id, body.pin()), me);
    }

    @PostMapping("/{id}/decline")
    public RequestResponse decline(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID me = CurrentUser.id(jwt);
        return RequestResponse.from(requests.decline(me, id), me);
    }

    @PostMapping("/{id}/cancel")
    public RequestResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID me = CurrentUser.id(jwt);
        return RequestResponse.from(requests.cancel(me, id), me);
    }
}
