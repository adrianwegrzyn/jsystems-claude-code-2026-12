package pl.course.copilot.llm.image;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.llm.client.UserPart;
import pl.course.copilot.llm.prompt.PromptId;
import pl.course.copilot.llm.prompt.PromptLibrary;

/** TAC-002-02: the image request carries only the scenario prompt and the image. */
class ImageRequestIsolationTest {

	private final PromptLibrary library = new PromptLibrary();
	private final ImageAnalyzer analyzer = new ImageAnalyzer(null, library, null);
	private final byte[] jpeg = new byte[] {(byte) 0xFF, (byte) 0xD8, 1, 2, 3, (byte) 0xFF, (byte) 0xD9};

	@ParameterizedTest
	@EnumSource(CaseType.class)
	void requestHasExactlyOneUserPartThatIsTheImage(CaseType type) {
		ImageAnalyzer.Request request = analyzer.buildRequest(type, jpeg);
		assertThat(request.userParts()).hasSize(1);
		assertThat(request.userParts().get(0)).isInstanceOf(UserPart.Jpeg.class);
		assertThat(((UserPart.Jpeg) request.userParts().get(0)).bytes()).isEqualTo(jpeg);
	}

	@ParameterizedTest
	@EnumSource(CaseType.class)
	void requestContainsNoCategoryOrModelNameText(CaseType type) {
		ImageAnalyzer.Request request = analyzer.buildRequest(type, jpeg);
		String all = (request.systemPrompt() + " " + request.userParts()).toLowerCase(Locale.ROOT);
		for (ReasonCategory category : ReasonCategory.values()) {
			assertThat(all).doesNotContain(category.labelPl().toLowerCase(Locale.ROOT));
		}
		assertThat(all).doesNotContain("nexon").doesNotContain("opis klienta");
	}

	@Test
	void systemPromptIsTheScenarioTemplateVerbatim() {
		assertThat(analyzer.buildRequest(CaseType.RETURN, jpeg).systemPrompt())
				.isEqualTo(library.template(PromptId.IMAGE_RETURN));
		assertThat(analyzer.buildRequest(CaseType.COMPLAINT, jpeg).systemPrompt())
				.isEqualTo(library.template(PromptId.IMAGE_COMPLAINT));
	}
}
