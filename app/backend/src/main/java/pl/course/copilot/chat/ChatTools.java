package pl.course.copilot.chat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.openai.core.JsonValue;
import com.openai.models.FunctionDefinition;
import com.openai.models.FunctionParameters;
import com.openai.models.chat.completions.ChatCompletionFunctionTool;
import com.openai.models.chat.completions.ChatCompletionTool;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.sampledata.HistoryEntry;
import pl.course.copilot.sampledata.OrderItemView;
import pl.course.copilot.sampledata.OrderView;
import pl.course.copilot.sampledata.ProductCards;
import pl.course.copilot.sampledata.SampleDataRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The three read-only, case-scoped tools of the case chat (ADR-002 section 3.7, AC-35, TAC-002-06). No tool takes a
 * customer or an order identifier: the case is bound by the service ({@link CaseScope}) and the customer is resolved
 * from the case's order. Arguments are validated by code; a bad argument is a tool result text, never an exception.
 * Results are compact Polish text, at most {@value #MAX_RESULT_CHARS} characters.
 */
@Component
public class ChatTools {

	static final String GET_CASE_ORDER = "get_case_order";
	static final String GET_CUSTOMER_HISTORY = "get_customer_history";
	static final String SEARCH_PRODUCT_CARDS = "search_product_cards";

	static final int MAX_RESULT_CHARS = 4000;
	static final int QUERY_MIN = 1;
	static final int QUERY_MAX = 200;
	private static final int MAX_HISTORY_LINES = 30;

	/** The case a tool call is bound to. {@code orderId} is null when the case has no verified order. */
	public record CaseScope(long caseId, Long orderId) {
	}

	/** A tool as the model sees it: name, Polish event label, description and the JSON schema of its parameters. */
	public record ToolSpec(String name, String label, String description, Map<String, Object> schema) {
	}

	private static final List<ToolSpec> SPECS = List.of(
			new ToolSpec(GET_CASE_ORDER, "Sprawdzam zamówienie",
					"Zwraca zamówienie tej sprawy (pozycje, status, data) albo informację o braku zamówienia. "
							+ "Nie przyjmuje żadnych argumentów.",
					objectSchema(Map.of(), List.of())),
			new ToolSpec(GET_CUSTOMER_HISTORY, "Sprawdzam historię klienta",
					"Zwraca historyczne reklamacje i zwroty klienta tej sprawy oraz jego sprawy w aplikacji. "
							+ "Nie przyjmuje żadnych argumentów, nie podaje się nazwiska ani identyfikatora.",
					objectSchema(Map.of(), List.of())),
			new ToolSpec(SEARCH_PRODUCT_CARDS, "Przeszukuję karty produktów",
					"Wyszukuje fragmenty kart produktów (cechy, gwarancja, znane problemy). Zwraca do 3 najlepiej "
							+ "pasujących sekcji z nazwami plików.",
					objectSchema(Map.of("query", Map.of("type", "string", "minLength", QUERY_MIN, "maxLength", QUERY_MAX,
							"description", "Słowa kluczowe do wyszukania, od 1 do 200 znaków.")), List.of("query"))));

	private final SampleDataRepository sampleData;
	private final ProductCards cards;
	private final JsonMapper mapper;

	public ChatTools(SampleDataRepository sampleData, ProductCards cards, JsonMapper mapper) {
		this.sampleData = sampleData;
		this.cards = cards;
		this.mapper = mapper;
	}

	// ---- definitions ----

	public static List<ToolSpec> specs() {
		return SPECS;
	}

	/** The tools in the form of a Chat Completions request. */
	public static List<ChatCompletionTool> definitions() {
		List<ChatCompletionTool> tools = new ArrayList<>();
		for (ToolSpec spec : SPECS) {
			FunctionParameters.Builder parameters = FunctionParameters.builder();
			spec.schema().forEach((k, v) -> parameters.putAdditionalProperty(k, JsonValue.from(v)));
			tools.add(ChatCompletionTool.ofFunction(ChatCompletionFunctionTool.builder()
					.function(FunctionDefinition.builder().name(spec.name()).description(spec.description())
							.parameters(parameters.build()).build())
					.build()));
		}
		return List.copyOf(tools);
	}

	/** The Polish label of the {@code tool} SSE event. */
	public static String label(String toolName) {
		return SPECS.stream().filter(s -> s.name().equals(toolName)).map(ToolSpec::label).findFirst()
				.orElse("Sprawdzam dane sprawy");
	}

	private static Map<String, Object> objectSchema(Map<String, Object> properties, List<String> required) {
		Map<String, Object> schema = new LinkedHashMap<>();
		schema.put("type", "object");
		schema.put("properties", properties);
		schema.put("required", required);
		schema.put("additionalProperties", false);
		return schema;
	}

	// ---- execution ----

	/** Runs one tool call for the case; never throws for bad arguments or an unknown tool. */
	public String execute(CaseScope scope, String name, String argumentsJson) {
		try {
			String result = switch (name == null ? "" : name) {
				case GET_CASE_ORDER -> caseOrder(scope);
				case GET_CUSTOMER_HISTORY -> customerHistory(scope);
				case SEARCH_PRODUCT_CARDS -> searchCards(argumentsJson);
				default -> "Błąd: nieznane narzędzie " + name + ".";
			};
			return cap(result);
		}
		catch (RuntimeException e) {
			return "Błąd: narzędzie " + name + " nie zwróciło danych.";
		}
	}

	private String caseOrder(CaseScope scope) {
		if (scope.orderId() == null) {
			return "brak zamówienia (sprawa bez zweryfikowanego zamówienia)";
		}
		Optional<OrderView> order = sampleData.findOrder(scope.orderId());
		if (order.isEmpty()) {
			return "brak zamówienia";
		}
		OrderView o = order.get();
		StringBuilder sb = new StringBuilder();
		sb.append("Zamówienie nr ").append(o.id()).append('\n');
		sb.append("Data zamówienia: ").append(o.orderDate()).append('\n');
		sb.append("Status: ").append(o.status()).append('\n');
		sb.append("Kraj klienta: ").append(o.customerCountry()).append('\n');
		sb.append("Pozycje:\n");
		for (OrderItemView i : o.items()) {
			sb.append("- pozycja ").append(i.id()).append(": ").append(i.productName()).append(" (")
					.append(i.category()).append("), ilość: ").append(i.quantity()).append(", cena jednostkowa: ")
					.append(String.format(Locale.ROOT, "%.2f", i.unitPrice())).append('\n');
		}
		return sb.toString().stripTrailing();
	}

	/** The customer comes from the case's order; the case itself is not listed as its own history. */
	private String customerHistory(CaseScope scope) {
		if (scope.orderId() == null) {
			return "brak zamówienia, więc brak historii klienta";
		}
		Optional<OrderView> order = sampleData.findOrder(scope.orderId());
		if (order.isEmpty()) {
			return "brak zamówienia, więc brak historii klienta";
		}
		List<HistoryEntry> history = sampleData.findCustomerHistory(order.get().customerId(), scope.caseId());
		if (history.isEmpty()) {
			return "brak wcześniejszych spraw klienta";
		}
		StringBuilder sb = new StringBuilder("Historia klienta (kontekst, najnowsze pierwsze), liczba wpisów: ")
				.append(history.size()).append('\n');
		int shown = Math.min(history.size(), MAX_HISTORY_LINES);
		for (HistoryEntry h : history.subList(0, shown)) {
			sb.append("- ").append(h.productName() == null ? "brak" : h.productName()).append("; typ: ")
					.append(typeLabel(h.type())).append("; decyzja: ")
					.append(h.decision() == null ? "brak" : decisionLabel(h.decision())).append("; źródło: ")
					.append("APP_CASE".equals(h.source()) ? "sprawa w aplikacji" : "historia sklepu").append('\n');
		}
		if (history.size() > shown) {
			sb.append("oraz ").append(history.size() - shown).append(" starszych wpisów\n");
		}
		return sb.toString().stripTrailing();
	}

	private String searchCards(String argumentsJson) {
		JsonNode args;
		try {
			args = mapper.readTree(argumentsJson == null || argumentsJson.isBlank() ? "{}" : argumentsJson);
		}
		catch (RuntimeException e) {
			return queryError();
		}
		JsonNode q = args == null ? null : args.get("query");
		if (q == null || !q.isString()) {
			return queryError();
		}
		String query = q.asString().strip();
		int length = query.codePointCount(0, query.length());
		if (length < QUERY_MIN || length > QUERY_MAX) {
			return queryError();
		}
		List<ProductCards.Hit> hits = cards.search(query);
		if (hits.isEmpty()) {
			return "Brak pasujących fragmentów kart produktów.";
		}
		StringBuilder sb = new StringBuilder();
		for (ProductCards.Hit h : hits) {
			sb.append('[').append(h.fileName()).append("] ").append(h.heading()).append('\n').append(h.text())
					.append("\n\n");
		}
		return sb.toString().stripTrailing();
	}

	private static String queryError() {
		return "Błąd: parametr query jest wymagany i musi być tekstem o długości od " + QUERY_MIN + " do " + QUERY_MAX
				+ " znaków.";
	}

	private static String cap(String text) {
		return text.length() <= MAX_RESULT_CHARS ? text : text.substring(0, MAX_RESULT_CHARS - 1) + "…";
	}

	private static String typeLabel(String stored) {
		try {
			return CaseType.valueOf(normalize(stored)).labelPl();
		}
		catch (RuntimeException e) {
			return stored == null ? "brak" : stored;
		}
	}

	private static String decisionLabel(String stored) {
		try {
			return Decision.valueOf(normalize(stored)).labelPl();
		}
		catch (RuntimeException e) {
			return stored == null ? "brak" : stored;
		}
	}

	private static String normalize(String stored) {
		return stored.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
	}
}
