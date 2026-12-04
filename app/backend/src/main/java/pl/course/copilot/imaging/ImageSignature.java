package pl.course.copilot.imaging;

import java.util.Optional;

import pl.course.copilot.common.ImageFormat;

/** Detects the accepted formats from magic bytes only (ADR-001 D-001-3). The file extension is never consulted. */
public final class ImageSignature {

	private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
	private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
	private static final byte[] RIFF = {'R', 'I', 'F', 'F'};
	private static final byte[] WEBP = {'W', 'E', 'B', 'P'};

	private ImageSignature() {
	}

	/**
	 * @param firstBytes the first bytes of the upload (the first 12 are inspected)
	 * @return the detected format, or empty when no accepted signature matches
	 */
	public static Optional<ImageFormat> detect(byte[] firstBytes) {
		if (firstBytes == null) {
			return Optional.empty();
		}
		if (matchesAt(firstBytes, 0, JPEG)) {
			return Optional.of(ImageFormat.JPEG);
		}
		if (matchesAt(firstBytes, 0, PNG)) {
			return Optional.of(ImageFormat.PNG);
		}
		if (matchesAt(firstBytes, 0, RIFF) && matchesAt(firstBytes, 8, WEBP)) {
			return Optional.of(ImageFormat.WEBP);
		}
		return Optional.empty();
	}

	private static boolean matchesAt(byte[] data, int offset, byte[] expected) {
		if (data.length < offset + expected.length) {
			return false;
		}
		for (int i = 0; i < expected.length; i++) {
			if (data[offset + i] != expected[i]) {
				return false;
			}
		}
		return true;
	}
}
