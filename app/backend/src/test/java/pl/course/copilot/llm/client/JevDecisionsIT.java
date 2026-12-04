package pl.course.copilot.llm.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import pl.course.copilot.llm.TestAppProperties;

class JevDecisionsIT {

	@Test
	void noulQuestionAboutPhotoReturnsTypedAnswer() throws Exception {
		var props = TestAppProperties.load();
		var jev = new JevClient(props, new ModelCallLogger());
		byte[] jpeg = Files.readAllBytes(Path.of("../../assets/example-images/phone-2.jpeg"));
		String ref = "img-" + UUID.randomUUID();
		var request = new JevRequest(props.jev().model(),
				List.of("Customer case photo: " + ref),
				Map.of("q_device", JevQuestion.noul("The image shows an electronic device.")),
				Map.of(ref, JevAsset.jpeg(Base64.getEncoder().encodeToString(jpeg))), null);
		JevResponse response = jev.decide(request, Duration.ofSeconds(60), "IT", "jev-it");
		JevAnswer answer = response.answers().get("q_device");
		assertThat(answer).isNotNull();
		assertThat(answer.type()).isEqualTo("noul");
		assertThat(answer.noul()).isBetween(0.0, 1.0);
		assertThat(response.usage()).isNotNull();
	}
}
