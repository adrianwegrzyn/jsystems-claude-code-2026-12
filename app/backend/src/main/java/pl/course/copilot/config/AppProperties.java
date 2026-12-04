package pl.course.copilot.config;

import java.time.Duration;
import java.time.LocalDate;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Application configuration, ADR-001 section 3.5. Defaults live in {@code application.yml}.
 */
@ConfigurationProperties("app")
@Validated
public record AppProperties(
		@NotNull LocalDate businessDate,
		@Valid @NotNull Limits limits,
		@Valid @NotNull Image image,
		@Valid @NotNull Jev jev,
		@Valid @NotNull Timeouts timeouts,
		@Valid @NotNull Models models,
		@Valid @NotNull Openrouter openrouter,
		@Valid @NotNull Analytics analytics,
		@Valid @NotNull Features features,
		@Valid @NotNull Db db,
		@Valid @NotNull SampleData sampleData) {

	public record Limits(
			@Positive int descriptionMinComplaint,
			@Positive int descriptionMax,
			@Positive int chatMessageMax,
			@Positive long imageMaxBytes,
			@Positive int historyEntries) {
	}

	public record Image(
			@Positive int maxEdgePx,
			@DecimalMin(value = "0", inclusive = false) @DecimalMax("1") double jpegQuality) {
	}

	public record Jev(@NotBlank String model, @Valid @NotNull Thresholds thresholds) {
	}

	/** Confidence thresholds, each in (0, 1]. */
	public record Thresholds(
			@DecimalMin(value = "0", inclusive = false) @DecimalMax("1") double j1,
			@DecimalMin(value = "0", inclusive = false) @DecimalMax("1") double j2,
			@DecimalMin(value = "0", inclusive = false) @DecimalMax("1") double j3,
			@DecimalMin(value = "0", inclusive = false) @DecimalMax("1") double j4) {
	}

	public record Timeouts(
			@NotNull Duration image,
			@NotNull Duration jev,
			@NotNull Duration agent,
			@NotNull Duration chatFirstToken,
			@NotNull Duration chatTotal) {
	}

	/** Model ids per role and the {@code reasoning_effort} sent with each call (ADR-002 section 3.1). */
	public record Models(
			@NotBlank String image,
			@NotBlank String agent,
			@NotBlank String analytics,
			@NotBlank String imageReasoningEffort,
			@NotBlank String agentReasoningEffort,
			@NotBlank String chatReasoningEffort,
			@NotBlank String analyticsReasoningEffort) {
	}

	/** The API key is checked by PreflightCheck (not by bean validation) and must never be logged. */
	public record Openrouter(
			@NotBlank String baseUrl,
			@NotBlank String decisionsUrl,
			String apiKey) {

		@Override
		public String toString() {
			return "Openrouter[baseUrl=" + baseUrl + ", decisionsUrl=" + decisionsUrl + ", apiKey=***]";
		}
	}

	public record Analytics(
			@Positive int rowLimit,
			@NotNull Duration queryTimeout,
			@Positive int maxCorrections) {
	}

	public record Features(boolean phase2, boolean phase3) {
	}

	public record Db(@NotBlank String path) {
	}

	public record SampleData(@NotBlank String dir) {
	}
}
