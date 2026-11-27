package com.minipay.web;

import com.minipay.security.CurrentUser;
import com.minipay.service.PaymentService;
import com.minipay.service.WalletService;
import com.minipay.web.dto.WalletDtos.DepositRequest;
import com.minipay.web.dto.WalletDtos.Receipt;
import com.minipay.web.dto.WalletDtos.SendRequest;
import com.minipay.web.dto.WalletDtos.WithdrawRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** The signed-in user's own wallet. The user id always comes from the verified token. */
@RestController
@RequestMapping("/api/wallet")
public class WalletController {

    static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

    private final WalletService wallet;

    public WalletController(WalletService wallet) {
        this.wallet = wallet;
    }

    @PostMapping("/deposits")
    public ResponseEntity<Receipt> deposit(@AuthenticationPrincipal Jwt jwt,
                                           @RequestHeader(IDEMPOTENCY_HEADER) String key,
                                           @Valid @RequestBody DepositRequest r) {
        UUID me = CurrentUser.id(jwt);
        return respond(me, wallet.deposit(me, key, r.amount(), r.channel(), r.account()));
    }

    @PostMapping("/withdrawals")
    public ResponseEntity<Receipt> withdraw(@AuthenticationPrincipal Jwt jwt,
                                            @RequestHeader(IDEMPOTENCY_HEADER) String key,
                                            @Valid @RequestBody WithdrawRequest r) {
        UUID me = CurrentUser.id(jwt);
        return respond(me, wallet.withdraw(me, key, r.amount(), r.channel(), r.account(), r.pin()));
    }

    @PostMapping("/transfers")
    public ResponseEntity<Receipt> send(@AuthenticationPrincipal Jwt jwt,
                                        @RequestHeader(IDEMPOTENCY_HEADER) String key,
                                        @Valid @RequestBody SendRequest r) {
        UUID me = CurrentUser.id(jwt);
        return respond(me, wallet.send(me, key, r.recipient(), r.amount(), r.note(), r.pin()));
    }

    @GetMapping("/recipients")
    public WalletService.Recipient lookup(@AuthenticationPrincipal Jwt jwt, @RequestParam("q") String query) {
        return wallet.lookup(CurrentUser.id(jwt), query);
    }

    @GetMapping("/activity")
    public List<WalletService.ActivityItem> activity(@AuthenticationPrincipal Jwt jwt,
                                                     @RequestParam(defaultValue = "30") int limit) {
        return wallet.activity(CurrentUser.id(jwt), limit);
    }

    /** Money in/out for today, this week, month and year (vs the previous one), plus the last 6 months. */
    @GetMapping("/stats")
    public WalletService.Stats stats(@AuthenticationPrincipal Jwt jwt,
                                     @RequestParam(name = "tz", required = false) String timeZone) {
        return wallet.stats(CurrentUser.id(jwt), timeZone);
    }

    /** 201 the first time; 200 with replayed=true when a retry hits an already-processed key. */
    private ResponseEntity<Receipt> respond(UUID me, PaymentService.Result result) {
        Receipt receipt = Receipt.of(result.transaction(), wallet.wallet(me).getBalance(), result.replayed());
        return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .header("Idempotent-Replayed", String.valueOf(result.replayed()))
                .body(receipt);
    }
}
