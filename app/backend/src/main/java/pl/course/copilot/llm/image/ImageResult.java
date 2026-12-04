package pl.course.copilot.llm.image;

import pl.course.copilot.common.ImageDescription;

/** Validated image description plus call metadata summed over the attempts (cost null when never reported). */
public record ImageResult(ImageDescription description, String model, long latencyMs, long promptTokens,
		long completionTokens, Double cost, int attempts) {
}
