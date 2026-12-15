package com.upcraft.crm.iam.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.upcraft.crm.iam.entity.RefreshTokenEntity;
import com.upcraft.crm.iam.enums.AccountStatus;

/**
 * Access to refresh tokens. Rotation and revocation are single UPDATE statements so two requests
 * using the same token cannot both succeed.
 */
public interface RefreshTokenRepository extends JpaRepository<RefreshTokenEntity, UUID> {

    /**
     * Finds a token by the SHA-256 hash of its value.
     *
     * @param tokenHash hex hash of the token the client presented
     * @return the stored token, or empty when unknown
     */
    Optional<RefreshTokenEntity> findByTokenHash(String tokenHash);

    /**
     * Marks a token as used, but only if it is still unused and not revoked. The returned count is
     * the proof: 1 means this caller won, 0 means the token was already used or revoked.
     *
     * @param tokenId the token to rotate
     * @param now the rotation time
     * @return rows changed (0 or 1)
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update RefreshTokenEntity refreshToken set refreshToken.rotatedAt = :now, refreshToken.updatedAt = :now "
            + "where refreshToken.id = :tokenId and refreshToken.rotatedAt is null and refreshToken.revokedAt is null")
    int markRotated(@Param("tokenId") UUID tokenId, @Param("now") Instant now);

    /**
     * Revokes every still-valid token of one login session (token reuse or logout).
     *
     * @param familyId the session family
     * @param now the revocation time
     * @return rows changed
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update RefreshTokenEntity refreshToken set refreshToken.revokedAt = :now, refreshToken.updatedAt = :now "
            + "where refreshToken.familyId = :familyId and refreshToken.revokedAt is null")
    int revokeFamily(@Param("familyId") UUID familyId, @Param("now") Instant now);

    /**
     * Returns when a login session started: the creation time of its first token.
     *
     * @param familyId the session id
     * @return the start time (the family must have at least one token)
     */
    @Query("select min(refreshToken.createdAt) from RefreshTokenEntity refreshToken "
            + "where refreshToken.familyId = :familyId")
    Instant findFamilyStartedAt(@Param("familyId") UUID familyId);

    /**
     * Tells whether a login session is still usable: one token of the family is unused, not revoked
     * and not expired, and the owning account is in the given state (ACTIVE for a working session).
     *
     * @param familyId the session id from the access token
     * @param userId the account from the access token; must own the session
     * @param requiredAccountStatus the state the account must be in
     * @param now the current time
     * @return true when the session is live
     */
    @Query("select case when count(refreshToken) > 0 then true else false end "
            + "from RefreshTokenEntity refreshToken, AppUserEntity appUser "
            + "where refreshToken.familyId = :familyId and refreshToken.userId = :userId "
            + "and appUser.id = refreshToken.userId and appUser.accountStatus = :requiredAccountStatus "
            + "and refreshToken.rotatedAt is null and refreshToken.revokedAt is null "
            + "and refreshToken.expiresAt > :now")
    boolean existsLiveSession(@Param("familyId") UUID familyId, @Param("userId") UUID userId,
            @Param("requiredAccountStatus") AccountStatus requiredAccountStatus, @Param("now") Instant now);
}
