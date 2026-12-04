package pl.course.copilot.cases.view;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import pl.course.copilot.cases.persistence.CaseImageRepository;
import pl.course.copilot.common.ApiException;
import pl.course.copilot.common.ErrorCode;

/** {@code GET /api/cases/{id}} and {@code GET /api/cases/{id}/image}, ADR-001 section 5. */
@RestController
public class CaseQueryController {

	private final CaseViewAssembler assembler;
	private final CaseImageRepository images;

	public CaseQueryController(CaseViewAssembler assembler, CaseImageRepository images) {
		this.assembler = assembler;
		this.images = images;
	}

	@GetMapping("/api/cases/{id}")
	public CaseView get(@PathVariable long id) {
		return assembler.assemble(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND,
				"Nie znaleziono sprawy"));
	}

	@GetMapping("/api/cases/{id}/image")
	public ResponseEntity<byte[]> image(@PathVariable long id) {
		CaseImageRepository.CaseImage image = images.find(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
				ErrorCode.NOT_FOUND, "Nie znaleziono zdjęcia"));
		return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG)
				.header(HttpHeaders.CACHE_CONTROL, "private, max-age=3600").body(image.jpeg());
	}
}
