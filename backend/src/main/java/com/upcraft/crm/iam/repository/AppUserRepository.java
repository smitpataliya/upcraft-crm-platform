package com.upcraft.crm.iam.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.upcraft.crm.iam.entity.AppUserEntity;
import com.upcraft.crm.iam.enums.AccountStatus;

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

    /**
     * Reads only the email of an account, so a new password can be checked against it.
     *
     * @param userId the account
     * @return the email, or empty when the account does not exist
     */
    @Query("select appUser.email from AppUserEntity appUser where appUser.id = :userId")
    Optional<String> findEmailById(@Param("userId") UUID userId);

    /**
     * Sets the first password of an invited account and makes it ACTIVE. A single UPDATE that only
     * matches an INVITED account without a password, so an invitation can never overwrite the password
     * of an account that is already in use.
     *
     * @param userId the invited account
     * @param passwordHash the encoded first password
     * @param invitedStatus the INVITED status the account must still have
     * @param activeStatus the ACTIVE status to set
     * @param now the update time
     * @return 1 when the account was activated, 0 otherwise
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AppUserEntity appUser set appUser.passwordHash = :passwordHash, "
            + "appUser.accountStatus = :activeStatus, appUser.updatedAt = :now "
            + "where appUser.id = :userId and appUser.accountStatus = :invitedStatus "
            + "and appUser.passwordHash is null")
    int activateInvitedAccount(@Param("userId") UUID userId, @Param("passwordHash") String passwordHash,
            @Param("invitedStatus") AccountStatus invitedStatus, @Param("activeStatus") AccountStatus activeStatus,
            @Param("now") Instant now);

    /**
     * Creates the password-less INVITED account of a new member, or finds the existing account of that email, through
     * the database function (the runtime role has no INSERT on this table). The function refuses to run unless a
     * business is bound to the transaction, and never changes an existing account.
     *
     * @param userId the id to give a new account
     * @param email the member's email (the function lower-cases it)
     * @param fullName the name to give a new account; ignored when the email already has an account
     * @return the account id, whether it was created, and its status
     */
    @Query(value = "select user_id as \"userId\", was_created as \"wasCreated\", account_status as \"accountStatus\" "
            + "from create_invited_account(:userId, :email, :fullName)", nativeQuery = true)
    InvitedAccountProjection createInvitedAccount(@Param("userId") UUID userId, @Param("email") String email,
            @Param("fullName") String fullName);
}
