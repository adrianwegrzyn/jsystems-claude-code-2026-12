package pl.course.copilot.llm.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.EquipmentCategory;

/** ADR-002 3.2: image prompts never say what the photo shows. */
class ImagePromptIsolationTest {

	private final PromptLibrary library = new PromptLibrary();

	private static List<String> forbidden() {
		List<String> words = new ArrayList<>(List.of("Nexon", "Aurix", "Velar", "Pixelon", "SonicWave", "PrimeLink",
				"laptop", "telefon", "smartfon", "monitor", "router", "tablet", "smartwatch", "zegarek", "słuchawk",
				"headphone", "smartphone"));
		for (EquipmentCategory c : EquipmentCategory.values()) {
			words.add(c.sampleValue());
			words.add(c.labelPl());
		}
		return words;
	}

	@Test
	void imagePromptsContainNoCategoryOrProductName() {
		for (PromptId id : List.of(PromptId.IMAGE_RETURN, PromptId.IMAGE_COMPLAINT)) {
			String text = library.template(id);
			for (String word : forbidden()) {
				assertThat(text).as(id + " must not contain " + word).doesNotContainIgnoringCase(word);
			}
		}
	}

	@Test
	void imagePromptsHaveNoPlaceholdersSoNothingCaseSpecificCanEnter() {
		assertThat(library.placeholders(PromptId.IMAGE_RETURN)).isEmpty();
		assertThat(library.placeholders(PromptId.IMAGE_COMPLAINT)).isEmpty();
	}

	@Test
	void imagePromptsRequestTheAdr002FieldsAndPolishDescription() {
		for (PromptId id : List.of(PromptId.IMAGE_RETURN, PromptId.IMAGE_COMPLAINT)) {
			assertThat(library.template(id)).contains("deviceSeen", "imageQuality", "damageVisible", "descriptionPl",
					"po polsku");
		}
		assertThat(library.template(PromptId.IMAGE_RETURN)).contains("signsOfUse", "appearsComplete", "inOriginalBox",
				"resellableAsNew");
		assertThat(library.template(PromptId.IMAGE_COMPLAINT)).contains("damageType", "plausibleCauses",
				"USER_MECHANICAL", "USER_LIQUID", "DEFECT", "UNKNOWN");
	}
}
