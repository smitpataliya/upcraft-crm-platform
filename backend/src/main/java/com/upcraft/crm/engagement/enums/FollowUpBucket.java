package com.upcraft.crm.engagement.enums;

import java.util.Arrays;
import java.util.Optional;

import org.springframework.modulith.NamedInterface;

/**
 * The three groups of the "my follow-ups" queue. They never overlap and together hold every open follow-up: overdue
 * (due before now), today (due from now to the end of today) and upcoming (due after today).
 */
@NamedInterface("api")
public enum FollowUpBucket {
    OVERDUE,
    TODAY,
    UPCOMING;

    /**
     * Finds a bucket by the word the API uses (lower case, for example "overdue").
     *
     * @param code the word sent by the caller
     * @return the bucket, or empty when the word is not one of the three
     */
    public static Optional<FollowUpBucket> findByCode(String code) {
        return Arrays.stream(values()).filter(bucket -> bucket.name().equalsIgnoreCase(code)).findFirst();
    }
}
