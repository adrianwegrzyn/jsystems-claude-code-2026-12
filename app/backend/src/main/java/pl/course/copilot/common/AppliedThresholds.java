package pl.course.copilot.common;

import java.time.Instant;

/** Thresholds in force when the case was processed. */
public record AppliedThresholds(double j1, double j2, double j3, double j4, Instant capturedAt) {
}
