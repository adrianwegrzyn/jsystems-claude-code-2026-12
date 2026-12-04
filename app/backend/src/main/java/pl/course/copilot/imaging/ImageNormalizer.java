package pl.course.copilot.imaging;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Iterator;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

import org.springframework.stereotype.Component;

import pl.course.copilot.common.ImageFormat;
import pl.course.copilot.config.AppProperties;

/**
 * Checks, decodes, resizes and re-encodes an uploaded photo (ADR-001 section 5 and 8, D-06). Check order: size, then
 * magic-byte signature, then decoding.
 */
@Component
public class ImageNormalizer {

	static final String MSG_TOO_LARGE = "Plik przekracza limit 10 MB";
	static final String MSG_FORMAT = "Dozwolone formaty: JPEG, PNG, WebP";
	static final String MSG_UNDECODABLE = "Nie udało się odczytać zdjęcia";

	private final AppProperties props;

	public ImageNormalizer(AppProperties props) {
		this.props = props;
	}

	/**
	 * @throws ImageRejectedException with the Polish message when the upload is too large, has no accepted signature
	 *                                or cannot be decoded
	 */
	public NormalizedImage normalize(byte[] upload) {
		if (upload.length > props.limits().imageMaxBytes()) {
			throw new ImageRejectedException(MSG_TOO_LARGE);
		}
		ImageFormat format = ImageSignature.detect(Arrays.copyOf(upload, Math.min(upload.length, 12)))
				.orElseThrow(() -> new ImageRejectedException(MSG_FORMAT));
		BufferedImage source = decode(upload);
		BufferedImage scaled = resize(flattenToRgb(source), props.image().maxEdgePx());
		try {
			byte[] jpeg = encodeJpeg(scaled, (float) props.image().jpegQuality());
			return new NormalizedImage(jpeg, scaled.getWidth(), scaled.getHeight(), format, upload.length);
		}
		catch (IOException e) {
			throw new IllegalStateException("JPEG encoding failed", e);
		}
	}

	/**
	 * The JDK JPEG reader returns a partial image for a truncated file and reports it only as a read warning, so any
	 * warning counts as "cannot be decoded".
	 */
	private static BufferedImage decode(byte[] upload) {
		AtomicBoolean warned = new AtomicBoolean(false);
		try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(upload))) {
			if (in == null) {
				throw new ImageRejectedException(MSG_UNDECODABLE);
			}
			Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
			if (!readers.hasNext()) {
				throw new ImageRejectedException(MSG_UNDECODABLE);
			}
			ImageReader reader = readers.next();
			try {
				reader.addIIOReadWarningListener((source, message) -> warned.set(true));
				reader.setInput(in, true, true);
				BufferedImage img = reader.read(0);
				if (warned.get() || img == null || img.getWidth() <= 0 || img.getHeight() <= 0) {
					throw new ImageRejectedException(MSG_UNDECODABLE);
				}
				return img;
			}
			finally {
				reader.dispose();
			}
		}
		catch (IOException | RuntimeException e) {
			if (e instanceof ImageRejectedException rejected) {
				throw rejected;
			}
			throw new ImageRejectedException(MSG_UNDECODABLE);
		}
	}

	/** Alpha is flattened onto white; JPEG cannot carry an alpha channel. */
	static BufferedImage flattenToRgb(BufferedImage source) {
		BufferedImage rgb = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = rgb.createGraphics();
		try {
			g.setColor(Color.WHITE);
			g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
			g.drawImage(source, 0, 0, null);
		}
		finally {
			g.dispose();
		}
		return rgb;
	}

	/** Scales so that the longest edge is at most {@code maxEdge}; never upscales. */
	static BufferedImage resize(BufferedImage rgb, int maxEdge) {
		int longest = Math.max(rgb.getWidth(), rgb.getHeight());
		if (longest <= maxEdge) {
			return rgb;
		}
		double factor = (double) maxEdge / longest;
		int w = Math.max(1, (int) Math.round(rgb.getWidth() * factor));
		int h = Math.max(1, (int) Math.round(rgb.getHeight() * factor));
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = out.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.drawImage(rgb, 0, 0, w, h, null);
		}
		finally {
			g.dispose();
		}
		return out;
	}

	static byte[] encodeJpeg(BufferedImage rgb, float quality) throws IOException {
		Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
		if (!writers.hasNext()) {
			throw new IllegalStateException("No JPEG writer available");
		}
		ImageWriter writer = writers.next();
		try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
				ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
			writer.setOutput(out);
			ImageWriteParam param = writer.getDefaultWriteParam();
			param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			param.setCompressionQuality(quality);
			writer.write(null, new IIOImage(rgb, null, null), param);
			out.flush();
			return bytes.toByteArray();
		}
		finally {
			writer.dispose();
		}
	}
}
