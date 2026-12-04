package pl.course.copilot.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

import pl.course.copilot.llm.TestAppProperties;
import pl.course.copilot.sampledata.ProductCards;
import tools.jackson.databind.json.JsonMapper;

/** TAC-002-06: no tool takes a customer or order identifier; the query of search_product_cards is 1-200 characters. */
class ChatToolsDefinitionTest {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();
	private static final ChatTools.CaseScope SCOPE = new ChatTools.CaseScope(1L, null);

	private static ChatTools tools() {
		Path kb = Path.of(TestAppProperties.load().sampleData().dir()).resolve("kb");
		return new ChatTools(null, new ProductCards(kb), MAPPER);
	}

	@Test
	void exactlyTheThreeReadOnlyTools() {
		assertThat(ChatTools.specs()).extracting(ChatTools.ToolSpec::name)
				.containsExactly("get_case_order", "get_customer_history", "search_product_cards");
		assertThat(ChatTools.definitions()).hasSize(3);
	}

	@Test
	void noToolParameterIsNamedOrDescribedAsACustomerOrOrderIdentifier() {
		for (ChatTools.ToolSpec spec : ChatTools.specs()) {
			@SuppressWarnings("unchecked")
			Map<String, Object> props = (Map<String, Object>) spec.schema().get("properties");
			assertThat(props).as(spec.name()).isNotNull();
			props.forEach((name, def) -> {
				String all = (name + " " + def).toLowerCase(Locale.ROOT);
				assertThat(all).as(spec.name() + "." + name)
						.doesNotContain("customer", "klient", "order", "zamówien", "zamowien", "identyfikator")
						.doesNotContainPattern("\bid\b");
			});
		}
		assertThat(ChatTools.specs().stream().filter(s -> !s.name().equals("search_product_cards")))
				.allSatisfy(s -> assertThat((Map<?, ?>) s.schema().get("properties")).isEmpty());
	}

	@Test
	void searchQuerySchemaDeclaresOneToTwoHundredCharacters() {
		ChatTools.ToolSpec search = ChatTools.specs().stream().filter(s -> s.name().equals("search_product_cards"))
				.findFirst().orElseThrow();
		@SuppressWarnings("unchecked")
		Map<String, Object> query = (Map<String, Object>) ((Map<String, Object>) search.schema().get("properties"))
				.get("query");
		assertThat(query).containsEntry("type", "string").containsEntry("minLength", 1).containsEntry("maxLength", 200);
		assertThat(search.schema().get("required")).isEqualTo(List.of("query"));
	}

	@Test
	void searchQueryLengthIsEnforcedByCodeAsAToolResultNotAnException() {
		ChatTools t = tools();
		assertThat(t.execute(SCOPE, "search_product_cards", "{\"query\":\"\"}")).startsWith("Błąd");
		assertThat(t.execute(SCOPE, "search_product_cards", "{\"query\":\"   \"}")).startsWith("Błąd");
		assertThat(t.execute(SCOPE, "search_product_cards", "{\"query\":\"" + "a".repeat(201) + "\"}"))
				.startsWith("Błąd");
		assertThat(t.execute(SCOPE, "search_product_cards", "{}")).startsWith("Błąd");
		assertThat(t.execute(SCOPE, "search_product_cards", "not json")).startsWith("Błąd");
		assertThat(t.execute(SCOPE, "search_product_cards", "{\"query\":\"" + "a".repeat(200) + "\"}"))
				.doesNotStartWith("Błąd");
		assertThat(t.execute(SCOPE, "search_product_cards", "{\"query\":\"migotanie ekranu OLED\"}"))
				.contains("aurix-probook-14.md");
		assertThat(t.execute(SCOPE, "no_such_tool", "{}")).startsWith("Błąd");
	}

	@Test
	void eachToolHasAPolishEventLabel() {
		assertThat(ChatTools.label("get_case_order")).isEqualTo("Sprawdzam zamówienie");
		assertThat(ChatTools.label("get_customer_history")).isEqualTo("Sprawdzam historię klienta");
		assertThat(ChatTools.label("search_product_cards")).isEqualTo("Przeszukuję karty produktów");
	}
}
