package pl.course.copilot.llm.prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.EnumMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.CaseType;

class PromptLibraryTest {

	private final PromptLibrary library = new PromptLibrary();

	@Test
	void allSevenResourcesArePresentAndNonEmpty() {
		for (PromptId id : PromptId.values()) {
			assertThat(library.template(id)).as(id.name()).isNotBlank();
		}
		for (CaseType type : CaseType.values()) {
			assertThat(library.policy(type)).as(type.name()).isNotBlank();
		}
		assertThat(PromptId.values()).hasSize(5);
	}

	@Test
	void templatesDoNotExposeTheHeaderComment() {
		for (PromptId id : PromptId.values()) {
			assertThat(library.template(id)).as(id.name()).doesNotContain("<!--");
		}
	}

	@Test
	void declaredPlaceholdersMatchThoseUsedInTheTemplate() {
		assertThat(library.placeholders(PromptId.AGENT_RETURN)).containsExactly("policy");
		assertThat(library.placeholders(PromptId.AGENT_COMPLAINT)).containsExactly("policy");
		assertThat(library.placeholders(PromptId.CHAT)).containsExactly("policy");
		assertThat(library.placeholders(PromptId.IMAGE_RETURN)).isEmpty();
		assertThat(library.placeholders(PromptId.IMAGE_COMPLAINT)).isEmpty();
	}

	@Test
	void fillReplacesThePlaceholder() {
		String filled = library.fill(PromptId.AGENT_RETURN, Map.of("policy", "TRESC-POLITYKI"));
		assertThat(filled).contains("TRESC-POLITYKI").doesNotContain("{{");
	}

	@Test
	void fillInsertsPolicyTextVerbatimEvenWithSpecialCharacters() {
		String filled = library.fill(PromptId.CHAT, Map.of("policy", "a $1 \\ b"));
		assertThat(filled).contains("a $1 \\ b");
	}

	@Test
	void fillRejectsAnUnfilledPlaceholder() {
		assertThatThrownBy(() -> library.fill(PromptId.AGENT_COMPLAINT, Map.of()))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("policy");
	}

	@Test
	void fillRejectsAnUnknownPlaceholder() {
		assertThatThrownBy(() -> library.fill(PromptId.AGENT_RETURN, Map.of("policy", "x", "other", "y")))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("other");
	}

	@Test
	void fillOnATemplateWithoutPlaceholdersRejectsAnyValue() {
		assertThat(library.fill(PromptId.IMAGE_RETURN, Map.of())).isEqualTo(library.template(PromptId.IMAGE_RETURN));
		assertThatThrownBy(() -> library.fill(PromptId.IMAGE_RETURN, Map.of("policy", "x")))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void aLibraryPointedAtAMissingPromptThrowsNamingIt() {
		Map<PromptId, String> prompts = new EnumMap<>(PromptLibrary.defaultPromptPaths());
		prompts.put(PromptId.CHAT, "prompts/does-not-exist.md");
		assertThatThrownBy(() -> new PromptLibrary(prompts, PromptLibrary.defaultPolicyPaths()))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("prompts/does-not-exist.md");
	}

	@Test
	void aLibraryPointedAtAMissingPolicyThrowsNamingIt() {
		Map<CaseType, String> policies = new EnumMap<>(PromptLibrary.defaultPolicyPaths());
		policies.put(CaseType.COMPLAINT, "policies/missing-policy.md");
		assertThatThrownBy(() -> new PromptLibrary(PromptLibrary.defaultPromptPaths(), policies))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("policies/missing-policy.md");
	}
}
