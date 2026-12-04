package pl.course.copilot.sampledata;

import java.util.List;

/**
 * One product card ({@code <app.sample-data.dir>/kb/*.md}) split into sections at the {@code ##} headings. The first
 * section holds the title and the header facts, its heading is the card title.
 */
public record ProductCard(String fileName, String title, List<Section> sections) {

	/** A section of a card; {@code text} is the body without the heading line. */
	public record Section(String heading, String text) {
	}
}
