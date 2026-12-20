package com.placement.auth.repository;

import com.placement.auth.entity.EmailVerificationOtp;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface EmailVerificationOtpRepository extends JpaRepository<EmailVerificationOtp, Long> {

    Optional<EmailVerificationOtp> findByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select otp from EmailVerificationOtp otp where otp.user.id = :userId")
    Optional<EmailVerificationOtp> findByUserIdForUpdate(@Param("userId") Long userId);
}
