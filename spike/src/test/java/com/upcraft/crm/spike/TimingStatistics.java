package com.upcraft.crm.spike;

import java.util.List;

/**
 * Computes the summary numbers for a list of timings. Uses the nearest-rank method so the result
 * is always one of the measured values, never an interpolated one.
 */
public final class TimingStatistics {

    private static final double MEDIAN_FRACTION = 0.50;
    private static final double P95_FRACTION = 0.95;

    private TimingStatistics() {
    }

    /**
     * Summarises the timings.
     *
     * @param durationsMillis measured durations in milliseconds; must not be empty
     * @return median, 95th percentile, mean and sample count
     * @throws IllegalArgumentException when the list is empty
     */
    public static TimingSummary summarize(List<Double> durationsMillis) {
        if (durationsMillis.isEmpty()) {
            throw new IllegalArgumentException("Cannot summarise an empty list of timings");
        }
        List<Double> sortedDurations = durationsMillis.stream().sorted().toList();
        double meanMillis = sortedDurations.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
        return new TimingSummary(
                pickNearestRank(sortedDurations, MEDIAN_FRACTION),
                pickNearestRank(sortedDurations, P95_FRACTION),
                meanMillis,
                sortedDurations.size());
    }

    /** Returns the value at the given fraction of a sorted list using the nearest-rank method. */
    private static double pickNearestRank(List<Double> sortedDurations, double fraction) {
        int rankIndex = (int) Math.ceil(fraction * sortedDurations.size()) - 1;
        return sortedDurations.get(Math.max(rankIndex, 0));
    }
}
