package pl.course.copilot.config;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ConfigController.class)
@AutoConfigureMockMvc
class ConfigControllerTest {

	@TestConfiguration
	static class Props {
		@Bean
		AppProperties appProperties() {
			return new AppProperties(LocalDate.of(2026, 7, 1),
					new AppProperties.Limits(10, 2000, 2000, 10485760L, 5),
					new AppProperties.Image(1568, 0.85),
					new AppProperties.Jev("m", new AppProperties.Thresholds(0.8, 0.8, 0.8, 0.8)),
					new AppProperties.Timeouts(Duration.ofSeconds(20), Duration.ofSeconds(15),
							Duration.ofSeconds(25), Duration.ofSeconds(5), Duration.ofSeconds(60)),
					new AppProperties.Models("a", "b", "c", "low", "low", "low", "low"),
					new AppProperties.Openrouter("http://x", "http://y", null),
					new AppProperties.Analytics(200, Duration.ofSeconds(5), 2),
					new AppProperties.Features(false, true),
					new AppProperties.Db("x.db"),
					new AppProperties.SampleData("dir"));
		}
	}

	@Autowired
	MockMvc mvc;

	@Test
	void returnsBusinessDateFeaturesAndLimits() throws Exception {
		mvc.perform(get("/api/config"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.businessDate", is("2026-07-01")))
				.andExpect(jsonPath("$.features.phase2", is(false)))
				.andExpect(jsonPath("$.features.phase3", is(true)))
				.andExpect(jsonPath("$.limits.descriptionMinComplaint", is(10)))
				.andExpect(jsonPath("$.limits.descriptionMax", is(2000)))
				.andExpect(jsonPath("$.limits.chatMessageMax", is(2000)))
				.andExpect(jsonPath("$.limits.imageMaxBytes", is(10485760)))
				.andExpect(jsonPath("$.limits.allowedFormats", contains("JPEG", "PNG", "WEBP")));
	}

	@Test
	void equipmentCategoriesInAc02Order() throws Exception {
		mvc.perform(get("/api/config"))
				.andExpect(jsonPath("$.equipmentCategories", hasSize(7)))
				.andExpect(jsonPath("$.equipmentCategories[*].label",
						contains("laptop", "monitor", "router", "smartfon", "smartwatch", "tablet", "słuchawki")))
				.andExpect(jsonPath("$.equipmentCategories[3].code", is("SMARTPHONE")));
	}

	@Test
	void reasonCategoriesPerTypeInAc03Order() throws Exception {
		mvc.perform(get("/api/config"))
				.andExpect(jsonPath("$.reasonCategories.RETURN[*].label",
						contains("Zmiana decyzji", "Nie spełnia oczekiwań", "Dostarczono niewłaściwy produkt")))
				.andExpect(jsonPath("$.reasonCategories.RETURN[0].code", is("CHANGED_MIND")))
				.andExpect(jsonPath("$.reasonCategories.COMPLAINT[*].label",
						contains("Problem z baterią", "Problemy z łącznością", "Uszkodzenie w transporcie",
								"Wada fabryczna", "Problemy z wydajnością", "Wada ekranu")));
	}

	@Test
	void stageDecisionAndNextStepLabels() throws Exception {
		mvc.perform(get("/api/config"))
				.andExpect(jsonPath("$.stageLabels.IMAGE", is("Analiza zdjęcia")))
				.andExpect(jsonPath("$.stageLabels.RULES", is("Reguły")))
				.andExpect(jsonPath("$.stageLabels.JEV", is("Model decyzyjny")))
				.andExpect(jsonPath("$.stageLabels.AGENT", is("Propozycja agenta")))
				.andExpect(jsonPath("$.decisionLabels.ACCEPTED", is("Uznana")))
				.andExpect(jsonPath("$.decisionLabels.REJECTED", is("Odrzucona")))
				.andExpect(jsonPath("$.decisionLabels.PARTIAL_REFUND", is("Częściowy zwrot")))
				.andExpect(jsonPath("$.nextStepLabels.READY", is("Propozycja gotowa")))
				.andExpect(jsonPath("$.nextStepLabels.NEEDS_REVIEW", is("Wymaga weryfikacji")))
				.andExpect(jsonPath("$.nextStepLabels.ASK_CUSTOMER", is("Dopytaj klienta")));
	}
}
