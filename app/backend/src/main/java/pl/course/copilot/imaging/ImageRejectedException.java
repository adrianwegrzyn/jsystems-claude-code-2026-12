package pl.course.copilot.imaging;

/**
 * The uploaded image is rejected. The message is the Polish text shown to the user; {@link #field()} names the
 * request field so that the caller can turn it into a field error.
 */
public class ImageRejectedException extends RuntimeException {

	public static final String FIELD = "image";

	public ImageRejectedException(String messagePl) {
		super(messagePl);
	}

	public String field() {
		return FIELD;
	}

	/** Polish message shown to the user. */
	public String detailPl() {
		return getMessage();
	}
}
