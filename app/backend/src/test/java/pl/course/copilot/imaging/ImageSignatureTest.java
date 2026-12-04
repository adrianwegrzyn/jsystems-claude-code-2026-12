package pl.course.copilot.imaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.ImageFormat;

class ImageSignatureTest {

	private static final Path EXAMPLES = Path.of("../../assets/example-images");

	private static byte[] head(String fileName) throws IOException {
		byte[] all = Files.readAllBytes(EXAMPLES.resolve(fileName));
		return Arrays.copyOf(all, Math.min(all.length, 12));
	}

	@Test
	void jpegPayloadWithPngNameIsDetectedAsJpeg() throws IOException {
		assertThat(ImageSignature.detect(head("laptop-1.png"))).contains(ImageFormat.JPEG);
	}

	@Test
	void realJpegFilesAreDetectedAsJpeg() throws IOException {
		assertThat(ImageSignature.detect(head("phone-1.jpg"))).contains(ImageFormat.JPEG);
		assertThat(ImageSignature.detect(head("phone-2.jpeg"))).contains(ImageFormat.JPEG);
		assertThat(ImageSignature.detect(head("phone-3.jpeg"))).contains(ImageFormat.JPEG);
	}

	@Test
	void realWebpFileIsDetectedAsWebp() throws IOException {
		assertThat(ImageSignature.detect(head("laptop-2.webp"))).contains(ImageFormat.WEBP);
	}

	@Test
	void pngSignatureIsDetected() {
		byte[] png = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D};
		assertThat(ImageSignature.detect(png)).contains(ImageFormat.PNG);
	}

	@Test
	void textBytesRenamedAsPngAreRejected() {
		byte[] text = "hello".getBytes(StandardCharsets.US_ASCII);
		assertThat(ImageSignature.detect(text)).isEmpty();
	}

	@Test
	void riffWithoutWebpMarkerIsRejected() {
		byte[] riffWave = "RIFF\u0000\u0000\u0000\u0000WAVE".getBytes(StandardCharsets.ISO_8859_1);
		assertThat(ImageSignature.detect(riffWave)).isEmpty();
	}

	@Test
	void emptyAndShortInputIsRejectedWithoutException() {
		assertThat(ImageSignature.detect(new byte[0])).isEqualTo(Optional.empty());
		assertThat(ImageSignature.detect(new byte[] {(byte) 0xFF, (byte) 0xD8})).isEmpty();
	}
}
