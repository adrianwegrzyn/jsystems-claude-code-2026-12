package pl.course.copilot.rules;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;

import org.springframework.stereotype.Component;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;

/**
 * Evaluates the rules R1-R7 (ADR-003 section 3.2). Pure and deterministic: the only clock is the business
 * date inside {@link RuleInput}; missing data yields "brak danych", never an exception.
 */
@Component
public class RuleEngine {

	static final int RETURN_WINDOW_DAYS = 14;
	static final int WARRANTY_MONTHS = 24;
	private static final String NONE = "brak";

	private final KnownIssueCatalogue catalogue;

	public RuleEngine(KnownIssueCatalogue catalogue) {
		this.catalogue = catalogue;
	}

	/** The seven results in ID order. */
	public List<RuleResult> evaluate(RuleInput in) {
		return List.of(r1(in), r2(in), r3(in), r4(in), r5(in), r6(in), r7(in));
	}

	private static RuleResult result(RuleId id, RuleOutcome outcome, LinkedHashMap<String, String> inputs,
			String explanation) {
		return new RuleResult(id, id.labelPl(), outcome, inputs, explanation);
	}

	private static LinkedHashMap<String, String> inputs(String... kv) {
		LinkedHashMap<String, String> m = new LinkedHashMap<>();
		for (int i = 0; i < kv.length; i += 2) {
			m.put(kv[i], kv[i + 1]);
		}
		return m;
	}

	private static String show(Object o) {
		return o == null ? NONE : o.toString();
	}

	private static String caseTypeLabel(RuleInput in) {
		return in.caseType().labelPl().toLowerCase();
	}

	private static String reasonLabel(RuleInput in) {
		return in.reasonCategory() == null ? NONE : in.reasonCategory().labelPl();
	}

	private static boolean wrongItem(RuleInput in) {
		return in.reasonCategory() == ReasonCategory.WRONG_ITEM_DELIVERED;
	}

	private static String sourceLabel(RuleInput in) {
		if ("ORDER".equals(in.purchaseDateSource())) {
			return "zamówienie";
		}
		if ("FORM".equals(in.purchaseDateSource())) {
			return "formularz";
		}
		return NONE;
	}

	// R1
	private RuleResult r1(RuleInput in) {
		String number = in.orderNumberEntered() == null || in.orderNumberEntered().isBlank()
				? "nie podano" : in.orderNumberEntered();
		var inputs = inputs("numer zamówienia", number);
		return switch (in.orderVerification()) {
			case VERIFIED -> result(RuleId.R1, RuleOutcome.SPELNIONA, inputs,
					"Zamówienie " + number + " istnieje w bazie.");
			case NOT_FOUND -> result(RuleId.R1, RuleOutcome.NIESPELNIONA, inputs,
					"Zamówienia " + number + " nie znaleziono w bazie.");
			case NOT_PROVIDED -> result(RuleId.R1, RuleOutcome.BRAK_DANYCH, inputs,
					"Nie podano numeru zamówienia.");
		};
	}

	// R2
	private RuleResult r2(RuleInput in) {
		boolean verified = in.orderVerification() == pl.course.copilot.common.OrderVerification.VERIFIED;
		String status = verified ? in.orderStatus() : null;
		if (status == null) {
			return result(RuleId.R2, RuleOutcome.BRAK_DANYCH, inputs("status zamówienia", NONE),
					"Brak zweryfikowanego zamówienia, status nieznany.");
		}
		return switch (status) {
			case "completed" -> result(RuleId.R2, RuleOutcome.SPELNIONA, inputs("status zamówienia", "zrealizowane"),
					"Zamówienie zostało zrealizowane.");
			case "cancelled" -> result(RuleId.R2, RuleOutcome.NIESPELNIONA, inputs("status zamówienia", "anulowane"),
					"Zamówienie anulowane.");
			case "pending" -> result(RuleId.R2, RuleOutcome.NIESPELNIONA, inputs("status zamówienia", "w realizacji"),
					"Zamówienie w realizacji.");
			default -> result(RuleId.R2, RuleOutcome.BRAK_DANYCH, inputs("status zamówienia", status),
					"Nieznany status zamówienia: " + status + ".");
		};
	}

	// R3
	private RuleResult r3(RuleInput in) {
		LocalDate purchase = in.effectivePurchaseDate();
		if (purchase == null) {
			return result(RuleId.R3, RuleOutcome.BRAK_DANYCH,
					inputs("data zakupu", NONE, "źródło daty zakupu", sourceLabel(in),
							"data biznesowa", in.businessDate().toString(), "dni od zakupu", NONE),
					"Brak daty zakupu, nie można policzyć dni.");
		}
		long days = days(in);
		return result(RuleId.R3, RuleOutcome.SPELNIONA,
				inputs("data zakupu", purchase.toString(), "źródło daty zakupu", sourceLabel(in),
						"data biznesowa", in.businessDate().toString(), "dni od zakupu", Long.toString(days)),
				"Od zakupu (" + purchase + ", źródło: " + sourceLabel(in) + ") minęło " + days + " dni.");
	}

	private static long days(RuleInput in) {
		return ChronoUnit.DAYS.between(in.effectivePurchaseDate(), in.businessDate());
	}

	// R4
	private RuleResult r4(RuleInput in) {
		if (in.caseType() == CaseType.COMPLAINT) {
			return result(RuleId.R4, RuleOutcome.NIE_DOTYCZY, inputs("typ sprawy", caseTypeLabel(in)),
					"Okno zwrotu nie dotyczy reklamacji.");
		}
		if (wrongItem(in)) {
			return result(RuleId.R4, RuleOutcome.NIE_DOTYCZY, inputs("kategoria przyczyny", reasonLabel(in)),
					"Dostarczono niewłaściwy produkt, 14-dniowe okno nie obowiązuje.");
		}
		if (in.effectivePurchaseDate() == null) {
			return result(RuleId.R4, RuleOutcome.BRAK_DANYCH,
					inputs("dni od zakupu", NONE, "limit", Integer.toString(RETURN_WINDOW_DAYS)),
					"Brak daty zakupu, nie można sprawdzić okna zwrotu.");
		}
		long days = days(in);
		boolean ok = days <= RETURN_WINDOW_DAYS;
		return result(RuleId.R4, ok ? RuleOutcome.SPELNIONA : RuleOutcome.NIESPELNIONA,
				inputs("dni od zakupu", Long.toString(days), "limit", Integer.toString(RETURN_WINDOW_DAYS)),
				ok ? "Zwrot mieści się w oknie " + RETURN_WINDOW_DAYS + " dni (" + days + " dni od zakupu)."
						: "Zwrot poza oknem " + RETURN_WINDOW_DAYS + " dni (" + days + " dni od zakupu).");
	}

	// R5
	private RuleResult r5(RuleInput in) {
		boolean applies = in.caseType() == CaseType.COMPLAINT || wrongItem(in);
		if (!applies) {
			return result(RuleId.R5, RuleOutcome.NIE_DOTYCZY,
					inputs("typ sprawy", caseTypeLabel(in), "kategoria przyczyny", reasonLabel(in)),
					"Gwarancja nie jest sprawdzana dla tego zwrotu.");
		}
		LocalDate purchase = in.effectivePurchaseDate();
		if (purchase == null) {
			return result(RuleId.R5, RuleOutcome.BRAK_DANYCH,
					inputs("data zakupu", NONE, "koniec gwarancji", NONE, "data biznesowa", in.businessDate().toString()),
					"Brak daty zakupu, nie można sprawdzić gwarancji.");
		}
		LocalDate end = purchase.plusMonths(WARRANTY_MONTHS);
		boolean ok = !in.businessDate().isAfter(end);
		return result(RuleId.R5, ok ? RuleOutcome.SPELNIONA : RuleOutcome.NIESPELNIONA,
				inputs("data zakupu", purchase.toString(), "koniec gwarancji", end.toString(),
						"data biznesowa", in.businessDate().toString()),
				ok ? "Gwarancja trwa do " + end + "." : "Gwarancja zakończyła się " + end + ".");
	}

	// R6
	private RuleResult r6(RuleInput in) {
		if (in.caseType() != CaseType.COMPLAINT) {
			return result(RuleId.R6, RuleOutcome.NIE_DOTYCZY, inputs("typ sprawy", caseTypeLabel(in)),
					"Znane problemy z karty dotyczą tylko reklamacji.");
		}
		if (in.effectiveProductId() == null) {
			return result(RuleId.R6, RuleOutcome.BRAK_DANYCH, inputs("produkt", NONE),
					"Nie ustalono produktu, nie można sprawdzić karty.");
		}
		String product = in.effectiveProductName() != null ? in.effectiveProductName()
				: "#" + in.effectiveProductId();
		LocalDate purchase = in.effectivePurchaseDate();
		KnownIssueLookup lookup = catalogue.lookup(in.effectiveProductId(), purchase);
		if (lookup.status() == KnownIssueLookup.Status.NO_CARD) {
			return result(RuleId.R6, RuleOutcome.BRAK_KARTY_PRODUKTU,
					inputs("produkt", product, "plik karty", NONE),
					"Produkt " + product + " nie ma karty w bazie wiedzy.");
		}
		KnownIssueEntry e = lookup.entry();
		LinkedHashMap<String, String> inputs = inputs("produkt", product, "plik karty", e.cardFile());
		if (e.hasBatchLimit()) {
			inputs.put("okres partii", batchLabel(e));
		}
		inputs.put("data zakupu", show(purchase));
		inputs.put("treść wpisu", e.quote());
		return switch (lookup.status()) {
			case NONE -> result(RuleId.R6, RuleOutcome.BRAK_ZNANEGO_PROBLEMU, inputs,
					"Karta produktu nie wskazuje znanego problemu.");
			case OUTSIDE_BATCH -> result(RuleId.R6, RuleOutcome.BRAK_ZNANEGO_PROBLEMU, inputs,
					"Data zakupu " + purchase + " jest poza okresem partii (" + batchLabel(e) + ").");
			case DATE_MISSING -> result(RuleId.R6, RuleOutcome.BRAK_DANYCH, inputs,
					"Brak daty zakupu, nie można ocenić okresu partii.");
			case APPLIES -> e.classification() == KnownIssueClassification.QUALIFIES
					? result(RuleId.R6, RuleOutcome.KWALIFIKUJE_SIE, inputs,
							"Karta opisuje znany problem, który kwalifikuje się do uznania: " + e.quote())
					: result(RuleId.R6, RuleOutcome.NIE_KWALIFIKUJE_SIE, inputs,
							"Karta opisuje problem, który się nie kwalifikuje: " + e.quote());
			case NO_CARD -> throw new IllegalStateException("handled above");
		};
	}

	private static String batchLabel(KnownIssueEntry e) {
		String from = e.batchFrom() == null ? "…" : e.batchFrom().toString();
		String to = e.batchTo() == null ? "…" : e.batchTo().toString();
		return from + " – " + to;
	}

	// R7
	private RuleResult r7(RuleInput in) {
		ReasonCategory r = in.reasonCategory();
		boolean sellerFault = r == ReasonCategory.WRONG_ITEM_DELIVERED || r == ReasonCategory.DAMAGED_IN_TRANSPORT;
		var inputs = inputs("kategoria przyczyny", reasonLabel(in));
		return sellerFault
				? result(RuleId.R7, RuleOutcome.SPELNIONA, inputs, "Przyczyna leży po stronie sklepu: " + reasonLabel(in) + ".")
				: result(RuleId.R7, RuleOutcome.NIE_DOTYCZY, inputs, "Przyczyna nie wskazuje winy sklepu.");
	}
}
