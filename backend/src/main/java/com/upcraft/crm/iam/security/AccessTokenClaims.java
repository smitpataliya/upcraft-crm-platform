package com.upcraft.crm.iam.security;

/**
 * Names of the custom claims in the access token, in one place so the code that writes the token and
 * the code that reads it can never disagree.
 */
public final class AccessTokenClaims {

    /** The business the token is bound to; absent until a business is chosen. */
    public static final String TENANT_ID = "tid";

    /** The login session the token belongs to; checked on every request so a revoked session stops working. */
    public static final String SESSION_ID = "sid";

    private AccessTokenClaims() {
    }
}
