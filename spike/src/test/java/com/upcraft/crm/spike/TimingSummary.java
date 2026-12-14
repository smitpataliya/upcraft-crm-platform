package com.upcraft.crm.spike;

import java.util.Locale;

/**
 * Summary of repeated timings of one measured operation.
 *
 * @param medianMillis the middle value (50th percentile, nearest rank)
 * @param p95Millis the 95th percentile (nearest rank)
 * @param meanMillis the arithmetic mean
 * @param sampleCount how many measured samples the summary is based on
 */
public record TimingSummary(double medianMillis, double p95Millis, double meanMillis, int sampleCount) {

    /**
     * Formats the summary for the report.
     *
     * @return a one-line text such as "median 0.120 ms, p95 0.300 ms, mean 0.150 ms (n=300)"
     */
    public String describe() {
        return String.format(Locale.ROOT, "median %.3f ms, p95 %.3f ms, mean %.3f ms (n=%d)",
                medianMillis, p95Millis, meanMillis, sampleCount);
    }

    /**
     * Compares this summary's median with a baseline's median.
     *
     * @param baselineSummary the summary to compare against
     * @return this median divided by the baseline median (1.0 means equal, 2.0 means twice as slow)
     */
    public double medianRatioTo(TimingSummary baselineSummary) {
        return medianMillis / baselineSummary.medianMillis();
    }
}
