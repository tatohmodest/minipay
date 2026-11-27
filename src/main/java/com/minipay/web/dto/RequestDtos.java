package com.minipay.web.dto;

import com.minipay.domain.PaymentRequest;
import com.minipay.service.PaymentRequestService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class RequestDtos {

    private RequestDtos() {
    }

    public record CreateRequest(
            @NotBlank @Size(max = 254) String from,
            @NotNull @Positive BigDecimal amount,
            @Size(max = 140) String note) {
    }

    public record PinBody(@NotBlank String pin) {
        @Override
        public String toString() {
            return "PinBody[***]";
        }
    }

    /** direction is from the viewer's side: INCOMING = someone asks me to pay; OUTGOING = I asked. */
    public record RequestResponse(UUID id, String direction, String requesterName, String payerName,
                                  BigDecimal amount, String currency, String note, String status,
                                  UUID transactionId, Instant createdAt, Instant updatedAt) {

        public static RequestResponse from(PaymentRequestService.View v, UUID viewerId) {
            PaymentRequest r = v.request();
            return new RequestResponse(r.getId(),
                    r.getPayerUserId().equals(viewerId) ? "INCOMING" : "OUTGOING",
                    v.requesterName(), v.payerName(), r.getAmount(), r.getCurrency(), r.getNote(),
                    r.getStatus().name(), r.getTransactionId(), r.getCreatedAt(), r.getUpdatedAt());
        }
    }
}
