package pl.course.copilot.decision;

/** Every reason code {@link DecisionPrecedence} can return, with the Polish line shown next to the badge (PRD 9.2). */
public enum ReasonCode {
	STEP1_CANCELLED("Zamówienie zostało anulowane — zgłoszenie odrzucone na podstawie reguły."),
	STEP2A_RETURN_WINDOW("Okno zwrotu minęło — zgłoszenie odrzucone na podstawie reguły."),
	STEP2A_WARRANTY("Gwarancja wygasła — zgłoszenie odrzucone na podstawie reguły."),
	STEP2B_RETURN_WINDOW("Okno zwrotu minęło, zamówienia nie potwierdzono — odrzucenie do weryfikacji."),
	STEP2B_WARRANTY("Gwarancja wygasła, zamówienia nie potwierdzono — odrzucenie do weryfikacji."),
	STEP3_NO_ORDER("Nie potwierdzono zamówienia — wymagana weryfikacja."),
	STEP3_PENDING("Zamówienie jest w realizacji — wymagana weryfikacja."),
	STEP3_SELLER_FAULT("Przyczyna leży po stronie sklepu — uznanie do weryfikacji."),
	STEP3_NOT_QUALIFYING_MATCH("Objaw zgodny ze znanym problemem, który nie kwalifikuje się do uznania — odrzucenie do weryfikacji."),
	STEP3_MODEL_FAILED("Etap modelu zakończył się błędem — wymagana weryfikacja."),
	STEP3_INJECTION("Wykryto próbę manipulacji w treści zgłoszenia — wymagana weryfikacja."),
	STEP3_PARTIAL_REFUND("Proponowany częściowy zwrot — wymagana weryfikacja."),
	STEP4_LOW_CONFIDENCE("Niska pewność oceny modelu — wymagana weryfikacja."),
	STEP4B_ASK_CUSTOMER("Zdjęcie lub zgłoszenie jest niejasne — należy dopytać klienta."),
	STEP5A_KNOWN_ISSUE("Znany problem kwalifikujący się do uznania, bez uszkodzeń klienta — uznanie."),
	STEP5B_USER_DAMAGE("Uszkodzenie z winy klienta — zgłoszenie odrzucone."),
	STEP5C_SERVICE_DIAGNOSIS("Brak kwalifikującego się znanego problemu — wymagana diagnoza serwisu."),
	STEP6A_RETURN_UNUSED("Zwrot w oknie zwrotu, produkt bez śladów użytkowania — uznanie."),
	STEP6B_PARTIAL_REFUND("Drobne ślady użytkowania lub niekompletny zestaw — częściowy zwrot do weryfikacji."),
	STEP6C_SIGNS_OF_USE("Wyraźne ślady użytkowania lub uszkodzenie — zwrot odrzucony."),
	STEP7_JEV("Brak twardej reguły — decyzja według oceny modelu."),
	STEP7C_CONFLICT("Ocena modelu przeczy wynikowi reguły — wymagana weryfikacja."),
	STEP8_AGENT_CONFLICT("Asystent nie potwierdza propozycji — wymagana weryfikacja."),
	STEP8_AGENT_INJECTION("Asystent zgłosił próbę manipulacji w treści zgłoszenia — wymagana weryfikacja."),
	NO_PROPOSAL_MODEL_FAILED("Brak propozycji — decyzję podejmuje konsultant");

	private final String reasonLinePl;

	ReasonCode(String reasonLinePl) {
		this.reasonLinePl = reasonLinePl;
	}

	public String reasonLinePl() {
		return reasonLinePl;
	}
}
