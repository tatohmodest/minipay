package com.minipay.momo;

import com.minipay.exception.NotFoundException;
import com.minipay.security.CurrentUser;
import com.minipay.service.WalletService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import com.minipay.domain.Channel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Real mobile money: deposit from, withdraw to, and send to any MTN / Orange number. */
@RestController
public class MomoController {

    private final WalletService wallet;
    private final MomoService momo;

    public MomoController(WalletService wallet, MomoService momo) {
        this.wallet = wallet;
        this.momo = momo;
    }

    public record DepositRequest(@NotNull @Positive BigDecimal amount, @NotNull Channel channel,
                                 @NotBlank @Size(max = 30) String phone) {
    }

    /** Withdraw to your own number, or send to anyone's number (name = who receives it). */
    public record PayoutRequest(@NotNull @Positive BigDecimal amount, @NotNull Channel channel,
                                @NotBlank @Size(max = 30) String phone, @Size(max = 80) String name,
                                @Size(max = 140) String note, @NotBlank String pin) {
        @Override
        public String toString() {
            return "PayoutRequest[amount=" + amount + ", channel=" + channel + "]";
        }
    }

    public record View(UUID id, String kind, String status, BigDecimal amount, BigDecimal fee, String currency,
                       String channel, String phone, String name, String message, Instant createdAt,
                       BigDecimal newBalance) {
        static View of(MomoPayment p, BigDecimal balance) {
            return new View(p.getId(), p.getKind().name(), p.getStatus().name(), p.getAmount(), p.getFee(),
                    p.getCurrency(), p.getChannel().name(), p.getPhone(), p.getBeneficiaryName(), p.getMessage(),
                    p.getCreatedAt(), balance);
        }
    }

    @PostMapping("/api/wallet/momo/deposits")
    public ResponseEntity<View> deposit(@AuthenticationPrincipal Jwt jwt, @RequestHeader("Idempotency-Key") String key,
                                        @Valid @RequestBody DepositRequest r) {
        UUID me = CurrentUser.id(jwt);
        return accepted(me, wallet.momoDeposit(me, key, r.amount(), r.channel(), r.phone()));
    }

    @PostMapping("/api/wallet/momo/payouts")
    public ResponseEntity<View> payout(@AuthenticationPrincipal Jwt jwt, @RequestHeader("Idempotency-Key") String key,
                                       @Valid @RequestBody PayoutRequest r) {
        UUID me = CurrentUser.id(jwt);
        return accepted(me, wallet.momoPayout(me, key, r.amount(), r.channel(), r.phone(), r.name(), r.note(), r.pin()));
    }

    /** The app polls this every few seconds while it shows "Approve on your phone" / "Sending…". */
    @GetMapping("/api/wallet/momo/{id}")
    public View status(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID me = CurrentUser.id(jwt);
        MomoPayment p = momo.get(id);
        if (!p.getUserId().equals(me)) {
            throw new NotFoundException("Payment", id);     // never reveal other people's payments
        }
        p = momo.refresh(id);
        return View.of(p, wallet.wallet(me).getBalance());
    }

    @GetMapping("/api/wallet/momo")
    public List<View> recent(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "10") int limit) {
        UUID me = CurrentUser.id(jwt);
        BigDecimal balance = wallet.wallet(me).getBalance();
        return momo.recent(me, limit).stream().map(p -> View.of(p, balance)).toList();
    }

    /**
     * PayUnit's callback. Public (PayUnit has no session), so the body is treated as a hint only:
     * MomoService asks PayUnit for the real status before moving any money.
     */
    @PostMapping("/api/payunit/notify")
    public Map<String, Boolean> notify(@RequestBody(required = false) Map<String, Object> body) {
        if (body != null) {
            Object data = body.get("data");
            Map<?, ?> nested = data instanceof Map<?, ?> m ? m : Map.of();
            for (String k : new String[]{"transaction_id", "reference", "pay_token", "payToken"}) {
                Object v = nested.get(k) != null ? nested.get(k) : body.get(k);
                if (v != null && String.valueOf(v).length() <= 100) {
                    momo.onNotify(String.valueOf(v));
                }
            }
        }
        return Map.of("received", true);
    }

    private ResponseEntity<View> accepted(UUID me, MomoPayment p) {
        HttpStatus status = p.isPending() ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(status).body(View.of(p, wallet.wallet(me).getBalance()));
    }
}
