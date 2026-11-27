package com.minipay.service;

import com.minipay.domain.Account;
import com.minipay.domain.AccountType;
import com.minipay.exception.NotFoundException;
import com.minipay.repository.AccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AccountService {

    private final AccountRepository accounts;
    private final SupportedCurrencies currencies;

    // Constructor injection: Spring passes the beans in. Fields can be final and tests can pass fakes.
    public AccountService(AccountRepository accounts, SupportedCurrencies currencies) {
        this.accounts = accounts;
        this.currencies = currencies;
    }

    /** Opens a customer wallet. ownerUserId may be null in tests that exercise the ledger alone. */
    @Transactional
    public Account open(UUID ownerUserId, String ownerName, String currencyCode) {
        String currency = currencies.require(currencyCode);
        return accounts.save(Account.user(ownerUserId, ownerName.trim(), currency));
    }

    /** Only customer accounts are visible through the API; settlement accounts are internal. */
    @Transactional(readOnly = true)
    public Account getUserAccount(UUID id) {
        return accounts.findById(id)
                .filter(a -> a.getType() == AccountType.USER)
                .orElseThrow(() -> new NotFoundException("Account", id));
    }

    @Transactional(readOnly = true)
    public Account walletOf(UUID userId) {
        return accounts.findFirstByOwnerUserId(userId)
                .orElseThrow(() -> new NotFoundException("Wallet for user", userId));
    }

    @Transactional(readOnly = true)
    public Account getSettlementAccount(String currency) {
        return accounts.findFirstByTypeAndCurrency(AccountType.SETTLEMENT, currency)
                .orElseThrow(() -> new NotFoundException("Settlement account", currency));
    }
}
