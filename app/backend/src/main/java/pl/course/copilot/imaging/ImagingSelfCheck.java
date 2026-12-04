package pl.course.copilot.imaging;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/**
 * Startup self-check (ADR-001 D-001-3, TAC-001-05): registers the TwelveMonkeys plug-ins inside the fat jar and
 * decodes a bundled WebP photo. Failure fails application startup.
 */
@Component
public class ImagingSelfCheck implements InitializingBean {

	private final Resource webp;

	public ImagingSelfCheck(@Value("classpath:imaging/selfcheck.webp") Resource webp) {
		this.webp = webp;
	}

	@Override
	public void afterPropertiesSet() {
		check();
	}

	public void check() {
		ImageIO.scanForPlugins();
		if (!webp.exists()) {
			throw new IllegalStateException("Imaging self-check resource not found: " + webp.getDescription());
		}
		BufferedImage img;
		try (InputStream in = webp.getInputStream()) {
			img = ImageIO.read(in);
		}
		catch (IOException | RuntimeException e) {
			throw new IllegalStateException("WebP decoding is unavailable: cannot decode " + webp.getDescription(), e);
		}
		if (img == null) {
			throw new IllegalStateException("WebP decoding is unavailable: no reader for " + webp.getDescription());
		}
	}
}
