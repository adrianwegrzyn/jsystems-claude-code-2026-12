package pl.course.copilot.imaging;

import pl.course.copilot.common.ImageFormat;

/**
 * An upload after normalisation: RGB JPEG with the longest edge within the configured limit.
 *
 * @param jpeg           the re-encoded JPEG bytes
 * @param width          width of {@code jpeg} in pixels
 * @param height         height of {@code jpeg} in pixels
 * @param originalFormat format detected from the magic bytes of the upload
 * @param originalBytes  size of the upload in bytes
 */
public record NormalizedImage(byte[] jpeg, int width, int height, ImageFormat originalFormat, int originalBytes) {
}
