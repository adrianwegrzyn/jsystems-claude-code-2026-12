package pl.course.copilot.imaging;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

class ImagingSelfCheckTest {

	@Test
	void passesWithBundledWebpResource() {
		assertThatCode(() -> new ImagingSelfCheck(new ClassPathResource("imaging/selfcheck.webp")).check())
				.doesNotThrowAnyException();
	}

	@Test
	void failsWhenResourceIsMissing() {
		assertThatThrownBy(() -> new ImagingSelfCheck(new ClassPathResource("imaging/missing.webp")).check())
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("imaging/missing.webp");
	}

	@Test
	void failsWhenResourceIsNotAWebpImage() {
		ByteArrayResource notImage = new ByteArrayResource("hello".getBytes());
		assertThatThrownBy(() -> new ImagingSelfCheck(notImage).check())
				.isInstanceOf(IllegalStateException.class);
	}
}
