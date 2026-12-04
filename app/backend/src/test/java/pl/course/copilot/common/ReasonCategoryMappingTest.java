package pl.course.copilot.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ReasonCategoryMappingTest {

	@Test
	void everySampleValueRoundTrips() {
		for (ReasonCategory c : ReasonCategory.values()) {
			assertThat(ReasonCategory.fromSampleValue(c.sampleValue())).isSameAs(c);
		}
	}

	@Test
	void unknownSampleValueIsRejected() {
		assertThatThrownBy(() -> ReasonCategory.fromSampleValue("something else"))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void sampleValuesMatchTheData() {
		assertThat(ReasonCategory.values()).extracting(ReasonCategory::sampleValue).containsExactly(
				"changed mind", "does not meet expectations", "wrong item delivered", "battery issue",
				"connectivity issues", "damaged in transport", "manufacturing defect", "performance issues",
				"screen defect");
	}

	@Test
	void forTypeKeepsDeclarationOrder() {
		assertThat(ReasonCategory.forType(CaseType.RETURN)).extracting(ReasonCategory::labelPl)
				.containsExactly("Zmiana decyzji", "Nie spełnia oczekiwań", "Dostarczono niewłaściwy produkt");
		assertThat(ReasonCategory.forType(CaseType.COMPLAINT)).extracting(ReasonCategory::labelPl).containsExactly(
				"Problem z baterią", "Problemy z łącznością", "Uszkodzenie w transporcie", "Wada fabryczna",
				"Problemy z wydajnością", "Wada ekranu");
	}

	@Test
	void equipmentCategoriesRoundTrip() {
		for (EquipmentCategory c : EquipmentCategory.values()) {
			assertThat(EquipmentCategory.fromSampleValue(c.sampleValue())).isSameAs(c);
		}
		assertThatThrownBy(() -> EquipmentCategory.fromSampleValue("toaster"))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
