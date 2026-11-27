package com.minipay.repository;

import com.minipay.domain.Account;
import com.minipay.domain.AccountType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    /**
     * Loads the account and takes a row lock (SELECT ... FOR UPDATE) until the transaction ends.
     * Any other request that wants to move money on this account waits here, so two transfers
     * can never both read the same old balance.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") UUID id);

    Optional<Account> findFirstByTypeAndCurrency(AccountType type, String currency);

    boolean existsByTypeAndCurrency(AccountType type, String currency);

    Optional<Account> findFirstByOwnerUserId(UUID ownerUserId);

    List<Account> findByIdIn(Collection<UUID> ids);

    List<Account> findByOwnerUserIdIn(Collection<UUID> ownerIds);

    List<Account> findByType(AccountType type);

    /** Total money customers hold, per currency (what MiniPay owes its users). */
    interface CurrencyTotal {
        String getCurrency();
        java.math.BigDecimal getTotal();
    }

    @Query("select a.currency as currency, sum(a.balance) as total from Account a where a.type = :type group by a.currency")
    List<CurrencyTotal> totalBalanceByCurrency(@Param("type") AccountType type);
}
