package pl.course.copilot.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class CsvParserTest {

	@Test
	void parsesPlainRecordsWithHeader() {
		var rows = CsvParser.parse("id,name\n1,Alpha\n2,Beta\n");
		assertThat(rows).containsExactly(List.of("id", "name"), List.of("1", "Alpha"), List.of("2", "Beta"));
	}

	@Test
	void keepsEmbeddedCommaInsideQuotes() {
		var rows = CsvParser.parse("a,b\n\"Doe, John\",x\n");
		assertThat(rows.get(1)).containsExactly("Doe, John", "x");
	}

	@Test
	void unescapesDoubledQuotes() {
		var rows = CsvParser.parse("a\n\"say \"\"hi\"\"\"\n");
		assertThat(rows.get(1)).containsExactly("say \"hi\"");
	}

	@Test
	void keepsEmbeddedNewlineInsideQuotes() {
		var rows = CsvParser.parse("a,b\n\"line1\nline2\",x\n");
		assertThat(rows).hasSize(2);
		assertThat(rows.get(1)).containsExactly("line1\nline2", "x");
	}

	@Test
	void emptyFieldsBecomeEmptyStrings() {
		var rows = CsvParser.parse("a,b,c\n1,,\n,,3\n");
		assertThat(rows.get(1)).containsExactly("1", "", "");
		assertThat(rows.get(2)).containsExactly("", "", "3");
	}

	@Test
	void handlesCrLfAndMissingFinalNewline() {
		var rows = CsvParser.parse("a,b\r\n1,2\r\n3,4");
		assertThat(rows).containsExactly(List.of("a", "b"), List.of("1", "2"), List.of("3", "4"));
	}

	@Test
	void ignoresBlankTrailingLines() {
		assertThat(CsvParser.parse("a\n1\n\n\n")).hasSize(2);
	}
}
