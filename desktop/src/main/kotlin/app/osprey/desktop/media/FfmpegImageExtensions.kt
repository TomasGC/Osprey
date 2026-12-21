package app.osprey.desktop.media

/** Photos `ImageIO` has no reader for and `ffmpeg` decodes (#62). A TIFF is not here: `ImageIO` reads it. */
val ffmpegImageExtensions = setOf(".webp", ".avif")

/**
 * Of those, the ones ffmpeg turns upright itself, by the rotation property of the container, like a HEIC. A WebP is not
 * one: ffmpeg only learned to turn it by its Exif tag in a late version, so Osprey turns it from the tag.
 */
val ffmpegTurnedImageExtensions = setOf(".avif")
