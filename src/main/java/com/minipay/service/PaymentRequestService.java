package com.minipay.service;

import com.minipay.domain.Account;
import com.minipay.domain.PaymentRequest;
import com.minipay.domain.PaymentRequestStatus;
import com.minipay.domain.Transaction;
import com.minipay.domain.TransactionType;
import com.minipay.domain.User;
import com.minipay.exception.ForbiddenException;
import com.minipay.exception.InvalidRequestException;
import com.minipay.exception.NotFoundException;
import com.minipay.repository.PaymentRequestRepository;
import com.minipay.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * "Receive money" by asking for it. A request is paid with the payer's PIN, declined by the payer,
 * or cancelled by the requester.
 */
@Service
public class PaymentRequestService {

    private final PaymentRequestRepository requests;
    private final UserRepository users;
    private final UserService userService;
    private final AccountService accountService;
    private final LedgerService ledger;
    private final TransactionTemplate tx;

    public PaymentRequestService(PaymentRequestRepository requests, UserRepository users, UserService userService,
                                 AccountService accountService, LedgerService ledger, TransactionTemplate tx) {
        this.requests = requests;
        this.users = users;
        this.userService = userService;
        this.accountService = accountService;
        this.ledger = ledger;
        this.tx = tx;
    }

    /** A request plus the names of both people, ready for the API. */
    public record View(PaymentRequest request, String requesterName, String payerName) {
    }

    public View create(UUID requesterId, String payerIdentifier, BigDecimal rawAmount, String note) {
        User payer = userService.findByIdentifier(payerIdentifier)
                .filter(User::isEmailVerified)
                .orElseThrow(() -> new NotFoundException("User", payerIdentifier));
        if (payer.getId().equals(requesterId)) {
            throw new InvalidRequestException("You cannot request money from yourself");
        }
        userService.requireActive(requesterId, true);
        Account mine = accountService.walletOf(requesterId);
        Account theirs = accountService.walletOf(payer.getId());
        if (!mine.getCurrency().equals(theirs.getCurrency())) {
            throw new InvalidRequestException(payer.getFullName() + "'s wallet is in " + theirs.getCurrency()
                    + "; yours is in " + mine.getCurrency());
        }
        BigDecimal amount = Money.validAmount(rawAmount, mine.getCurrency());
        String cleanNote = note == null || note.isBlank() ? null : note.trim();
        PaymentRequest saved = requests.save(new PaymentRequest(requesterId, payer.getId(), amount,
                mine.getCurrency(), cleanNote));
        return views(List.of(saved)).get(0);
    }

    public List<View> list(UUID userId) {
        return views(requests.findInvolving(userId, PageRequest.of(0, 50)));
    }

    /**
     * Pays a request. The PIN is checked first, in its own transaction, so a wrong attempt is counted
     * even though we stop. Then ONE transaction locks the request row, moves the money and marks it PAID:
     * a double click waits on the lock, then sees PAID and does nothing.
     */
    public View pay(UUID userId, UUID requestId, String pin) {
        userService.requireActive(userId, true);
        userService.verifyPin(userId, pin);
        PaymentRequest paid = tx.execute(status -> {
            PaymentRequest r = lockOwnedBy(requestId, userId, true);
            if (r.getStatus() == PaymentRequestStatus.PAID) {
                return r; // already paid by an earlier click: same result, no second payment
            }
            userService.requireActive(r.getRequesterUserId(), false);
            Account from = accountService.walletOf(r.getPayerUserId());
            Account to = accountService.walletOf(r.getRequesterUserId());
            Transaction t = ledger.move(TransactionType.TRANSFER, from.getId(), to.getId(), r.getAmount(),
                    r.getCurrency(), "request:" + r.getId(), "request:" + r.getId(), r.getNote());
            r.markPaid(t.getId());
            return r;
        });
        return views(List.of(paid)).get(0);
    }

    public View decline(UUID userId, UUID requestId) {
        PaymentRequest r = tx.execute(status -> {
            PaymentRequest locked = lockOwnedBy(requestId, userId, true);
            locked.decline();
            return locked;
        });
        return views(List.of(r)).get(0);
    }

    public View cancel(UUID userId, UUID requestId) {
        PaymentRequest r = tx.execute(status -> {
            PaymentRequest locked = lockOwnedBy(requestId, userId, false);
            locked.cancel();
            return locked;
        });
        return views(List.of(r)).get(0);
    }

    /** Loads and locks the request, and checks the caller is the payer (or the requester). */
    private PaymentRequest lockOwnedBy(UUID requestId, UUID userId, boolean asPayer) {
        PaymentRequest r = requests.findByIdForUpdate(requestId)
                .orElseThrow(() -> new NotFoundException("Payment request", requestId));
        UUID owner = asPayer ? r.getPayerUserId() : r.getRequesterUserId();
        if (!owner.equals(userId)) {
            // Answer "not found" rather than "forbidden" to someone who is not part of this request,
            // so request ids cannot be probed.
            if (!r.getPayerUserId().equals(userId) && !r.getRequesterUserId().equals(userId)) {
                throw new NotFoundException("Payment request", requestId);
            }
            throw new ForbiddenException(asPayer ? "Only the payer can do this" : "Only the requester can do this");
        }
        return r;
    }

    private List<View> views(Collection<PaymentRequest> list) {
        Map<UUID, User> byId = users.findAllById(list.stream()
                        .flatMap(r -> Stream.of(r.getRequesterUserId(), r.getPayerUserId())).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        return list.stream().map(r -> new View(r,
                byId.get(r.getRequesterUserId()).getFullName(),
                byId.get(r.getPayerUserId()).getFullName())).toList();
    }
}
