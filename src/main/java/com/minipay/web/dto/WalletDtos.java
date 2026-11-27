package com.minipay.web.dto;

import com.minipay.domain.Channel;
import com.minipay.domain.Transaction;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class WalletDtos {

    private WalletDtos() {
    }

    public record DepositRequest(
            @NotNull @Positive BigDecimal amount,
            @NotNull Channel channel,
            @Size(max = 30) String account) {
    }

    public record WithdrawRequest(
            @NotNull @Positive BigDecimal amount,
            @NotNull Channel channel,
            @Size(max = 30) String account,
            @NotBlank String pin) {
        @Override
        public String toString() {
            return "WithdrawRequest[amount=" + amount + ", channel=" + channel + "]";
        }
    }

    public record SendRequest(
            @NotBlank @Size(max = 254) String recipient,
            @NotNull @Positive BigDecimal amount,
            @Size(max = 140) String note,
            @NotBlank String pin) {
        @Override
        public String toString() {
            return "SendRequest[recipient=" + recipient + ", amount=" + amount + "]";
        }
    }

    /** What the app shows after a payment: the transaction and the wallet's new balance. */
    public record Receipt(UUID transactionId, String type, BigDecimal amount, BigDecimal fee, String currency,
                          String reference, Instant createdAt, BigDecimal newBalance, boolean replayed) {
        public static Receipt of(Transaction t, BigDecimal newBalance, boolean replayed) {
            return new Receipt(t.getId(), t.getType().name(), t.getAmount(), t.getFee(), t.getCurrency(),
                    t.getReference(), t.getCreatedAt(), newBalance, replayed);
        }
    }
}
