package pl.course.copilot.llm.image;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.config.AppProperties;
import pl.course.copilot.imaging.ImageNormalizer;
import pl.course.copilot.llm.TestAppProperties;
import pl.course.copilot.llm.client.ModelCallLogger;
import pl.course.copilot.llm.client.OpenRouterChatClient;
import pl.course.copilot.llm.prompt.PromptLibrary;

/** Real IMAGE model, every example photo in both scenarios. Asserts structure only, never what the photo shows. */
class ImageAnalyzerIT {

	private static final AppProperties PROPS = TestAppProperties.load();
	private static final ImageAnalyzer ANALYZER = new ImageAnalyzer(
			new OpenRouterChatClient(PROPS, new ModelCallLogger()), new PromptLibrary(), PROPS);
	private static final ImageNormalizer NORMALIZER = new ImageNormalizer(PROPS);

	static List<Arguments> cases() {
		return List.of("laptop-1.png", "laptop-2.webp", "phone-1.jpg", "phone-2.jpeg", "phone-3.jpeg").stream()
				.flatMap(f -> java.util.stream.Stream.of(Arguments.of(f, CaseType.RETURN),
						Arguments.of(f, CaseType.COMPLAINT)))
				.toList();
	}

	@ParameterizedTest(name = "{0} {1}")
	@MethodSource("cases")
	void returnsValidStructuredDescription(String file, CaseType type) throws Exception {
		byte[] jpeg = NORMALIZER.normalize(Files.readAllBytes(Path.of("../../assets/example-images/" + file))).jpeg();
		ImageResult result = ANALYZER.analyze(type, jpeg, "image-it");
		ImageDescription d = result.description();
		assertThat(d.deviceSeen()).isNotBlank();
		assertThat(d.imageQuality()).isNotNull();
		assertThat(d.descriptionPl()).isNotBlank();
		if (type == CaseType.RETURN) {
			assertThat(d.signsOfUse()).isNotNull();
			assertThat(d.appearsComplete()).isNotNull();
			assertThat(d.inOriginalBox()).isNotNull();
			assertThat(d.resellableAsNew()).isNotNull();
			assertThat(d.plausibleCauses()).isNull();
		}
		else {
			assertThat(d.plausibleCauses()).isNotEmpty();
			assertThat(d.plausibleCauses()).allSatisfy(c -> assertThat(c.cause()).isNotNull());
			assertThat(d.signsOfUse()).isNull();
		}
		assertThat(result.model()).isNotBlank();
		assertThat(result.promptTokens()).isPositive();
		assertThat(result.attempts()).isBetween(1, 2);
	}
}
