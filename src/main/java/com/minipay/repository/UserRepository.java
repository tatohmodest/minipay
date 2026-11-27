package com.minipay.repository;

import com.minipay.domain.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    Optional<User> findByPhone(String phone);

    boolean existsByEmail(String email);

    boolean existsByPhone(String phone);

    long countByEmailVerifiedTrue();

    long countByFrozenTrue();

    /** Admin search by name, email or phone (parameters are bound, never concatenated: no SQL injection). */
    @Query("select u from User u where lower(u.fullName) like :q or lower(u.email) like :q or u.phone like :q "
            + "order by u.createdAt desc")
    java.util.List<User> search(@Param("q") String likePattern, org.springframework.data.domain.Pageable pageable);

    java.util.List<User> findAllByOrderByCreatedAtDesc(org.springframework.data.domain.Pageable pageable);

    /** Row lock so two PIN checks at once cannot both read "4 failed attempts". */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);
}
