package pl.course.copilot.llm.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.llm.ModelRole;
import pl.course.copilot.llm.TestAppProperties;

class ChatStructuredOutputIT {

	record Description(String deviceSeen, boolean damageVisible) {
	}

	@Test
	void realPhotoParsesIntoRecord() throws Exception {
		var props = TestAppProperties.load();
		var client = new OpenRouterChatClient(props, new ModelCallLogger());
		byte[] jpeg = Files.readAllBytes(Path.of("../../assets/example-images/phone-2.jpeg"));
		StructuredResult<Description> result = client.structured(ModelRole.IMAGE,
				"You inspect a single photo. Describe what you see as JSON: deviceSeen is a short free-text name "
						+ "of the main object you see; damageVisible is true only if you see visible damage.",
				List.of(UserPart.text("Describe this photo."), UserPart.jpeg(jpeg)), Description.class,
				Duration.ofSeconds(60));
		assertThat(result.value().deviceSeen()).isNotBlank();
		assertThat(result.promptTokens()).isPositive();
	}
}
