package pl.course.copilot.cases.validation;

/**
 * Number of multipart parts named {@code image} that the controller received. Format, size and decoding are
 * checked by the image normaliser, not here. The controller passes {@code null} when no image part was sent.
 */
public record ImagePart(int count) {
}
