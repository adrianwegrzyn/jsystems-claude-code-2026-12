package pl.course.copilot.llm.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class AgentAndChatPromptTest {

	private final PromptLibrary library = new PromptLibrary();

	@Test
	void agentPromptsCarryTheRequiredRules() {
		for (PromptId id : List.of(PromptId.AGENT_RETURN, PromptId.AGENT_COMPLAINT)) {
			assertThat(library.template(id)).as(id.name()).contains("{{policy}}", "obliczone przez kod",
					"Nie zmieniasz", "identyfikator", "wyłącznie liczb", "niezaufan", "injectionSuspected",
					"ownReadingAgrees", "disagreementPl", "justificationPl", "nextStepInstructionsPl",
					"customerQuestionsPl", "Nie piszesz powitania");
		}
	}

	@Test
	void chatPromptCarriesTheRequiredRules() {
		assertThat(library.template(PromptId.CHAT)).contains("{{policy}}",
				"Mogę pomóc tylko w sprawach zwrotów i reklamacji tej sprawy.", "kontrolek w panelu", "get_case_order",
				"get_customer_history", "search_product_cards", "w procentach", "kontekstem", "innych klientów");
	}
}
