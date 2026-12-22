package com.placement.auth.repository;

import com.placement.auth.entity.OAuthHandoffCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface OAuthHandoffCodeRepository extends JpaRepository<OAuthHandoffCode, Long> {

    Optional<OAuthHandoffCode> findByCodeHash(String codeHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from OAuthHandoffCode c join fetch c.user where c.codeHash = :codeHash")
    Optional<OAuthHandoffCode> findByCodeHashForUpdate(@Param("codeHash") String codeHash);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from OAuthHandoffCode c where c.expiresAt < :cutoff")
    int deleteAllExpiredBefore(@Param("cutoff") Instant cutoff);
}
