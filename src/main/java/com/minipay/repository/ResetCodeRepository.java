package com.minipay.repository;

import com.minipay.domain.ResetCode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ResetCodeRepository extends JpaRepository<ResetCode, UUID> {

    Optional<ResetCode> findByUserIdAndPurpose(UUID userId, ResetCode.Purpose purpose);
}
