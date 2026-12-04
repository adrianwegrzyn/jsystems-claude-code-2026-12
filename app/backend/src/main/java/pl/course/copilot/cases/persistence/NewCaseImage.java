package pl.course.copilot.cases.persistence;

import pl.course.copilot.common.ImageFormat;

/** The reduced JPEG copy stored with a case; the original upload is never stored. */
public record NewCaseImage(byte[] jpeg, int width, int height, ImageFormat originalFormat, long originalBytes) {
}
