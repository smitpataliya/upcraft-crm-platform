package com.upcraft.crm.iam.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.upcraft.crm.iam.entity.AppUserEntity;

/**
 * Access to login identities. The table is global (no tenant filter), so this repository
 * deliberately offers only lookup by id and by email and the login bookkeeping updates: nothing
 * that lists users.
 */
public interface AppUserRepository extends JpaRepository<AppUserEntity, UUID> {

    /**
     * Finds an account by email, ignoring case. The deleted_at condition matches the partial unique
     * index so the lookup uses it.
     *
     * @param normalizedEmail the email already trimmed and lower-cased by the caller
     * @return the account, or empty when no such email exists
     */
    @Query("select appUser from AppUserEntity appUser "
            + "where lower(appUser.email) = :normalizedEmail and appUser.deletedAt is null")
    Optional<AppUserEntity> findByNormalizedEmail(@Param("normalizedEmail") String normalizedEmail);

    /**
     * Counts one wrong password atomically and locks the account when the limit is reached. A single
     * UPDATE statement, so parallel guessing cannot undercount.
     *
     * @param userId the account that was tried
     * @param maxAttempts wrong passwords allowed before the lock
     * @param lockedUntil lock end time used when this attempt reaches the limit
     * @param now current time for the updated_at column
     * @return the number of rows changed (1 when the account exists)
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AppUserEntity appUser set appUser.failedLoginCount = appUser.failedLoginCount + 1, "
            + "appUser.lockedUntil = case when appUser.failedLoginCount + 1 >= :maxAttempts "
            + "then :lockedUntil else appUser.lockedUntil end, appUser.updatedAt = :now "
            + "where appUser.id = :userId")
    int registerFailedLogin(@Param("userId") UUID userId, @Param("maxAttempts") int maxAttempts,
            @Param("lockedUntil") Instant lockedUntil, @Param("now") Instant now);

    /**
     * Clears the lockout counters after a successful login and records the time.
     *
     * @param userId the account that signed in
     * @param now the sign-in time
     * @return the number of rows changed
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AppUserEntity appUser set appUser.failedLoginCount = 0,appUser.lockedUntil = null, "
            + "appUser.lastLoginAt = :now, appUser.updatedAt = :now where appUser.id = :userId")
    int registerSuccessfulLogin(@Param("userId") UUID userId, @Param("now") Instant now);

    /**
     * Stores a replacement password hash (algorithm upgrade after a successful login). A single
     * UPDATE so a concurrent login cannot fail on a version conflict.
     *
     * @param userId the account
     * @param passwordHash the new encoded hash
     * @param now the update time
     * @return the number of rows changed
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AppUserEntity appUser set appUser.passwordHash = :passwordHash, appUser.updatedAt = :now "
            + "where appUser.id = :userId")
    int updatePasswordHash(@Param("userId") UUID userId, @Param("passwordHash") String passwordHash,
            @Param("now") Instant now);
}
