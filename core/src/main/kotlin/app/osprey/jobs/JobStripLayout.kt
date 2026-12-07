package app.osprey.jobs

/**
 * The most of the window's height the job strip may take (#175); past it the strip scrolls. Without a limit, five
 * finished jobs and every queued one pushed the sidebar's History, Settings and Trash, and the screen above the strip,
 * out of the window.
 */
const val JOB_STRIP_MAX_SHARE = 1f / 3f

/** The job strip's test tag, so a test can measure the strip itself on both platforms. */
const val JOB_STRIP_TAG = "job-strip"
