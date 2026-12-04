package pl.course.copilot.llm.client;

import com.fasterxml.jackson.annotation.JsonProperty;

/** An image asset: standard padded base64 without the data: prefix. toString never prints the data. */
public record JevAsset(String type, String format, @JsonProperty("data_base64") String dataBase64) {

	public static JevAsset jpeg(String base64) {
		return new JevAsset("image", "jpeg", base64);
	}

	@Override
	public String toString() {
		return "JevAsset[type=" + type + ", format=" + format + ", data_base64=***]";
	}
}
