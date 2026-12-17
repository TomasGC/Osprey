package app.osprey.desktop.media

/**
 * Extensions of photos that `ImageIO` has no reader for and `ffmpeg` decodes, already turned upright by their Exif or
 * rotation property, like a HEIC (#62). A TIFF is not here: `ImageIO` reads it, and leaves its turn to the Exif tag.
 */
val ffmpegImageExtensions = setOf(".webp", ".avif")
