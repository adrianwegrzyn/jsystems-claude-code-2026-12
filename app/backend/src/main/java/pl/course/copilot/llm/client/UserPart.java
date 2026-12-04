package pl.course.copilot.llm.client;

import java.util.Base64;

/** A user message part: text or a JPEG sent as a data URL. */
public sealed interface UserPart {

	record Text(String text) implements UserPart {
	}

	record Jpeg(byte[] bytes) implements UserPart {
		public String dataUrl() {
			return "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(bytes);
		}

		@Override
		public String toString() {
			return "Jpeg[" + bytes.length + " bytes]";
		}
	}

	static UserPart text(String text) {
		return new Text(text);
	}

	static UserPart jpeg(byte[] bytes) {
		return new Jpeg(bytes);
	}
}
