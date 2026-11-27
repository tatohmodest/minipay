package com.minipay.config;

import com.minipay.domain.Account;
import com.minipay.domain.AccountType;
import com.minipay.repository.AccountRepository;
import com.minipay.service.SupportedCurrencies;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs once at startup: makes sure each supported currency has its two system accounts:
 * SETTLEMENT (the other side of deposits and withdrawals) and REVENUE (where fees go).
 */
@Component
@Order(1)
public class SettlementAccountInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SettlementAccountInitializer.class);

    private final AccountRepository accounts;
    private final SupportedCurrencies currencies;

    public SettlementAccountInitializer(AccountRepository accounts, SupportedCurrencies currencies) {
        this.accounts = accounts;
        this.currencies = currencies;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (String currency : currencies.all()) {
            if (!accounts.existsByTypeAndCurrency(AccountType.SETTLEMENT, currency)) {
                accounts.save(Account.settlement(currency));
                log.info("Created settlement account for {}", currency);
            }
            if (!accounts.existsByTypeAndCurrency(AccountType.REVENUE, currency)) {
                accounts.save(Account.revenue(currency));
                log.info("Created revenue (fees) account for {}", currency);
            }
        }
    }
}
