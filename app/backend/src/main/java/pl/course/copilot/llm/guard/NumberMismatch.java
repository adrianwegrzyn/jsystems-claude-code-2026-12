package pl.course.copilot.llm.guard;

import pl.course.copilot.common.RuleId;

/** A number, day count, month count or date in model text that does not match the rule values (AC-18). */
public record NumberMismatch(Kind kind, String found, RuleId rule, String expected) {

	public enum Kind { DAYS, MONTHS, DATE }

	public String toNotePl() {
		return "Uwaga: wartość " + found + " różni się od wyniku reguły " + rule.name() + " (" + expected + ").";
	}
}
