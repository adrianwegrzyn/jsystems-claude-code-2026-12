package pl.course.copilot.imaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import pl.course.copilot.common.ImageFormat;
import pl.course.copilot.config.AppProperties;
import pl.course.copilot.llm.TestAppProperties;

class ImageNormalizerTest {

	private static final Path EXAMPLES = Path.of("../../assets/example-images");
	private static final int TEN_MB = 10 * 1024 * 1024;

	private static ImageNormalizer normalizer;

	@BeforeAll
	static void setUp() {
		ImageIO.scanForPlugins();
		AppProperties props = TestAppProperties.load();
		normalizer = new ImageNormalizer(props);
	}

	private static byte[] file(String name) throws IOException {
		return Files.readAllBytes(EXAMPLES.resolve(name));
	}

	private static BufferedImage decode(byte[] jpeg) throws IOException {
		BufferedImage img = ImageIO.read(new ByteArrayInputStream(jpeg));
		assertThat(img).as("output must be decodable JPEG").isNotNull();
		return img;
	}

	@Test
	void jpegWithPngNameIsNormalisedAndResizedWithinBudget() throws IOException {
		byte[] upload = file("laptop-1.png");
		NormalizedImage out = normalizer.normalize(upload);

		assertThat(out.originalFormat()).isEqualTo(ImageFormat.JPEG);
		assertThat(out.originalBytes()).isEqualTo(upload.length);
		assertThat(Math.max(out.width(), out.height())).isLessThanOrEqualTo(1568);
		assertThat(out.jpeg().length).isLessThanOrEqualTo(600 * 1024);
		assertThat(Arrays.copyOf(out.jpeg(), 3)).containsExactly((byte) 0xFF, (byte) 0xD8, (byte) 0xFF);

		BufferedImage decoded = decode(out.jpeg());
		assertThat(decoded.getWidth()).isEqualTo(out.width());
		assertThat(decoded.getHeight()).isEqualTo(out.height());
		// 3024x3135 scaled so that the longest edge (height) is 1568
		assertThat(out.height()).isEqualTo(1568);
		assertThat(out.width()).isEqualTo(1512);
	}

	@Test
	void smallJpegIsNotUpscaled() throws IOException {
		BufferedImage source = ImageIO.read(new ByteArrayInputStream(file("phone-2.jpeg")));
		NormalizedImage out = normalizer.normalize(file("phone-2.jpeg"));

		assertThat(out.originalFormat()).isEqualTo(ImageFormat.JPEG);
		assertThat(out.width()).isEqualTo(source.getWidth()).isEqualTo(387);
		assertThat(out.height()).isEqualTo(source.getHeight()).isEqualTo(516);
		assertThat(decode(out.jpeg()).getWidth()).isEqualTo(387);
	}

	@Test
	void everyRealJpegAndWebpSampleIsAccepted() throws IOException {
		for (String name : new String[] {"phone-1.jpg", "phone-2.jpeg", "phone-3.jpeg"}) {
			NormalizedImage out = normalizer.normalize(file(name));
			assertThat(out.originalFormat()).as(name).isEqualTo(ImageFormat.JPEG);
			assertThat(Math.max(out.width(), out.height())).as(name).isLessThanOrEqualTo(1568);
			decode(out.jpeg());
		}
	}

	@Test
	void webpIsReencodedAsRgbJpeg() throws IOException {
		NormalizedImage out = normalizer.normalize(file("laptop-2.webp"));

		assertThat(out.originalFormat()).isEqualTo(ImageFormat.WEBP);
		assertThat(Arrays.copyOf(out.jpeg(), 3)).containsExactly((byte) 0xFF, (byte) 0xD8, (byte) 0xFF);
		BufferedImage decoded = decode(out.jpeg());
		assertThat(decoded.getType()).isNotEqualTo(BufferedImage.TYPE_CUSTOM);
		assertThat(decoded.getColorModel().hasAlpha()).isFalse();
		assertThat(Math.max(out.width(), out.height())).isLessThanOrEqualTo(1568);
	}

	@Test
	void textBytesRenamedAsPngAreRejectedWithFormatMessage() {
		byte[] text = "hello".getBytes(StandardCharsets.US_ASCII);

		assertThatThrownBy(() -> normalizer.normalize(text))
				.isInstanceOfSatisfying(ImageRejectedException.class, e -> {
					assertThat(e.field()).isEqualTo("image");
					assertThat(e.getMessage()).isEqualTo("Dozwolone formaty: JPEG, PNG, WebP");
				});
	}

	@Test
	void tenMegabytesPlusOneByteIsRejectedAsOversizeBeforeSignatureCheck() {
		byte[] oversize = new byte[TEN_MB + 1];

		assertThatThrownBy(() -> normalizer.normalize(oversize))
				.isInstanceOfSatisfying(ImageRejectedException.class, e -> {
					assertThat(e.field()).isEqualTo("image");
					assertThat(e.getMessage()).isEqualTo("Plik przekracza limit 10 MB");
				});
	}

	@Test
	void truncatedJpegIsRejectedAsUndecodable() throws IOException {
		byte[] full = file("phone-1.jpg");
		byte[] truncated = Arrays.copyOf(full, 1000);

		assertThatThrownBy(() -> normalizer.normalize(truncated))
				.isInstanceOfSatisfying(ImageRejectedException.class, e -> {
					assertThat(e.field()).isEqualTo("image");
					assertThat(e.getMessage()).isEqualTo("Nie udało się odczytać zdjęcia");
				});
	}
}
