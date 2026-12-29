package app.osprey.actions.dates

import app.osprey.text.assertEquals
import app.osprey.text.english
import java.time.ZoneOffset
import java.time.ZoneId
import app.osprey.jobs.RecordingJobControl
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FileEntry
import app.osprey.filesystem.FileTimestamps
import app.osprey.filesystem.FirstTimestampWriteFails
import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.history.FileState
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.media.MediaDate
import app.osprey.media.MediaDateSource
import app.osprey.media.utcToLocal
import java.time.Instant
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val DAY: Instant = Instant.parse("2019-05-04T12:00:00Z")

class DatesPlannerTest {

    @Test
    fun `plan marks a file unfixable when nothing resolves`() {
        val fs = FakeFileSystemRepository()
        fs.addFile(fs.root, "random.jpg", "not a real jpeg".toByteArray())
        val planner = DatesPlanner(fs, FakeMediaMetadataReader())

        val plan = planner.plan(fs.root)

        assertEquals(emptyList<DatesFix>(), plan.fixes)
        assertEquals(listOf("random.jpg"), plan.unfixable.map { it.name })
    }

    @Test
    fun `plan falls back to the filename when metadata resolves nothing`() {
        val fs = FakeFileSystemRepository()
        fs.addFile(fs.root, "IMG_20170425_152602.jpg", "not a real jpeg".toByteArray())
        val planner = DatesPlanner(fs, FakeMediaMetadataReader())

        val plan = planner.plan(fs.root)

        assertEquals(emptyList<FileEntry>(), plan.unfixable)
        assertEquals(1, plan.fixes.size)
        val fix = plan.fixes.single()
        assertEquals("IMG_20170425_152602.jpg", fix.name)
        assertEquals(LocalDateTime.of(2017, 4, 25, 15, 26, 2), fix.dateTime)
        assertEquals(MediaDateSource.FILENAME, fix.source)
    }

    @Test
    fun `plan dates a video shot in another timezone with the time in its name`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        val video = fs.addFile(fs.root, "VID_20200710_134500.mp4")
        val container = utcToLocal(LocalDateTime.of(2020, 7, 10, 8, 0, 0))
        reader.setCaptureDateTime(video, MediaDate(container, MediaDateSource.VIDEO_METADATA))
        val planner = DatesPlanner(fs, reader)

        val plan = planner.plan(fs.root)

        val fix = plan.fixes.single()
        assertEquals(LocalDateTime.of(2020, 7, 10, 13, 45, 0), fix.dateTime)
        assertEquals(MediaDateSource.FILENAME, fix.source)
        assertEquals(0 to 1, planner.describe(plan) {})
    }

    @Test
    fun `plan dates a video the same before and after Standardize renamed it`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        val container = MediaDate(utcToLocal(LocalDateTime.of(2020, 7, 10, 8, 0, 0)), MediaDateSource.VIDEO_METADATA)
        reader.setCaptureDateTime(fs.addFile(fs.root, "VID_20200710_134500.mp4"), container)
        reader.setCaptureDateTime(fs.addFile(fs.root, "VID_2020-07-10_13-45-00.mp4"), container)

        val fixes = DatesPlanner(fs, reader).plan(fs.root).fixes

        assertEquals(2, fixes.size)
        assertEquals(setOf(LocalDateTime.of(2020, 7, 10, 13, 45, 0)), fixes.map { it.dateTime }.toSet())
        assertEquals(setOf(MediaDateSource.FILENAME), fixes.map { it.source }.toSet())
    }

    @Test
    fun `plan dates a standardized photo with no metadata from its name`() {
        val fs = FakeFileSystemRepository()
        fs.addFile(fs.root, "IMG_2016-08-28_19-30-34.jpg")

        val fix = DatesPlanner(fs, FakeMediaMetadataReader()).plan(fs.root).fixes.single()

        assertEquals(LocalDateTime.of(2016, 8, 28, 19, 30, 34), fix.dateTime)
        assertEquals(MediaDateSource.FILENAME, fix.source)
    }

    @Test
    fun `plan ignores the files inside a subfolder`() {
        val fs = FakeFileSystemRepository()
        val subfolder = fs.addFolder(fs.root, "subdir")
        fs.addFile(subfolder, "IMG_20170425_152602.jpg")
        val planner = DatesPlanner(fs, FakeMediaMetadataReader())

        val plan = planner.plan(fs.root)

        assertEquals(emptyList<DatesFix>(), plan.fixes)
        assertEquals(emptyList<FileEntry>(), plan.unfixable)
    }

    @Test
    fun `plan ignores directories`() {
        val fs = FakeFileSystemRepository()
        fs.addFolder(fs.root, "subdir")
        val planner = DatesPlanner(fs, FakeMediaMetadataReader())

        val plan = planner.plan(fs.root)

        assertEquals(emptyList<DatesFix>(), plan.fixes)
        assertEquals(emptyList<FileEntry>(), plan.unfixable)
    }

    @Test
    fun `plan ignores a reader date before 1970 and falls back to the filename`() {
        // An MP4 with no creation time reports its 1904 epoch (Android's MediaMetadataRetriever).
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        val video = fs.addFile(fs.root, "VID_20170425_152602.mp4")
        reader.setCaptureDateTime(
            video,
            MediaDate(LocalDateTime.of(1904, 1, 1, 0, 0, 0), MediaDateSource.VIDEO_METADATA),
        )

        val fix = DatesPlanner(fs, reader).plan(fs.root).fixes.single()

        assertEquals(LocalDateTime.of(2017, 4, 25, 15, 26, 2), fix.dateTime)
        assertEquals(MediaDateSource.FILENAME, fix.source)
    }

    @Test
    fun `plan ignores a year-zero EXIF date and falls back to the filename`() {
        // EXIF "0000:00:00 00:00:00" (an unset camera clock) parses to year 0 on desktop.
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        val photo = fs.addFile(fs.root, "IMG_20230101_000000.jpg")
        reader.setCaptureDateTime(photo, MediaDate(LocalDateTime.of(-1, 11, 27, 23, 9, 2), MediaDateSource.EXIF))

        val fix = DatesPlanner(fs, reader).plan(fs.root).fixes.single()

        assertEquals(LocalDateTime.of(2023, 1, 1, 0, 0, 0), fix.dateTime)
        assertEquals(MediaDateSource.FILENAME, fix.source)
    }

    @Test
    fun `plan marks a file unfixable when its reader date is before 1970 and its name has no date`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        val photo = fs.addFile(fs.root, "DSC_0210.jpg")
        reader.setCaptureDateTime(photo, MediaDate(LocalDateTime.of(1904, 1, 1, 0, 0, 0), MediaDateSource.EXIF))

        val plan = DatesPlanner(fs, reader).plan(fs.root)

        assertEquals(emptyList<DatesFix>(), plan.fixes)
        assertEquals(listOf("DSC_0210.jpg"), plan.unfixable.map { it.name })
    }

    @Test
    fun `plan keeps a reader date of exactly 1970-01-01`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        val photo = fs.addFile(fs.root, "DSC_0210.jpg")
        reader.setCaptureDateTime(photo, MediaDate(LocalDateTime.of(1970, 1, 1, 0, 0, 0), MediaDateSource.EXIF))

        val fix = DatesPlanner(fs, reader).plan(fs.root).fixes.single()

        assertEquals(LocalDateTime.of(1970, 1, 1, 0, 0, 0), fix.dateTime)
        assertEquals(MediaDateSource.EXIF, fix.source)
    }

    @Test
    fun `describe separates metadata from filename sources and logs the unfixable`() {
        val fs = FakeFileSystemRepository()
        val planner = DatesPlanner(fs, FakeMediaMetadataReader())
        fs.addFile(fs.root, "d.jpg")
        val plan = DatesPlan(
            fixes = listOf(
                DatesFix(
                    fs.addFile(fs.root, "a.jpg"),
                    "a.jpg",
                    LocalDateTime.of(2020, 1, 1, 0, 0, 0),
                    MediaDateSource.EXIF,
                ),
                DatesFix(
                    fs.addFile(fs.root, "b.jpg"),
                    "b.jpg",
                    LocalDateTime.of(2020, 1, 2, 0, 0, 0),
                    MediaDateSource.VIDEO_METADATA,
                ),
                DatesFix(
                    fs.addFile(fs.root, "c.jpg"),
                    "c.jpg",
                    LocalDateTime.of(2020, 1, 3, 0, 0, 0),
                    MediaDateSource.FILENAME,
                ),
            ),
            unfixable = fs.list(fs.root).filter { it.name == "d.jpg" },
        )
        val logs = mutableListOf<String>()

        val (fixedFromMetadata, fixedFromFilename) = planner.describe(plan) { logs.add(it.english()) }

        assertEquals(2, fixedFromMetadata)
        assertEquals(1, fixedFromFilename)
        assertTrue(logs.any { it.contains("UNFIXABLE") })
    }

    private fun twoFixes(fs: FakeFileSystemRepository) {
        fs.addFile(fs.root, "IMG_20170425_152602.jpg")
        fs.addFile(fs.root, "IMG_20180101_000000.jpg")
    }

    @Test
    fun `plan reports each file`() {
        val fs = FakeFileSystemRepository()
        twoFixes(fs)
        fs.addFolder(fs.root, "sub")
        val control = RecordingJobControl()

        DatesPlanner(fs, FakeMediaMetadataReader()).plan(fs.root, control)

        assertEquals(listOf("IMG_20170425_152602.jpg", "IMG_20180101_000000.jpg"), control.reports.map { it.current })
        assertEquals(setOf(2), control.reports.map { it.total }.toSet())
    }

    @Test
    fun `plan stops when asked and keeps what it had`() {
        val fs = FakeFileSystemRepository()
        twoFixes(fs)

        val plan = DatesPlanner(fs, FakeMediaMetadataReader()).plan(fs.root, RecordingJobControl(stopAfterReports = 1))

        assertEquals(1, plan.fixes.size)
    }

    @Test
    fun `apply sets the created and modified time of every file from its resolved date`() {
        val fs = FakeFileSystemRepository()
        twoFixes(fs)
        val planner = DatesPlanner(fs, FakeMediaMetadataReader())
        val plan = planner.plan(fs.root)
        val control = RecordingJobControl()

        val fixed = planner.apply(plan, ZoneOffset.UTC, control)

        assertEquals(2, fixed)
        val expected = LocalDateTime.of(2017, 4, 25, 15, 26, 2).toInstant(ZoneOffset.UTC)
        val first = fs.readTimestamps(plan.fixes.first { it.name == "IMG_20170425_152602.jpg" }.entry)
        assertEquals(expected, first.created)
        assertEquals(expected, first.modified)
        assertEquals(listOf("IMG_20170425_152602.jpg", "IMG_20180101_000000.jpg"), control.reports.map { it.current })
    }

    @Test
    fun `a stopped apply leaves the other files as they were`() {
        val fs = FakeFileSystemRepository()
        twoFixes(fs)
        val planner = DatesPlanner(fs, FakeMediaMetadataReader())
        val plan = planner.plan(fs.root)

        val fixed = planner.apply(plan, ZoneOffset.UTC, RecordingJobControl(stopAfterReports = 1))

        assertEquals(1, fixed)
        assertEquals(listOf(null), plan.fixes.map { fs.readTimestamps(it.entry).modified }.filter { it == null })
    }

    @Test
    fun `apply uses the system zone when none is given`() {
        val fs = FakeFileSystemRepository()
        fs.addFile(fs.root, "IMG_20170425_152602.jpg")
        val planner = DatesPlanner(fs, FakeMediaMetadataReader())
        val plan = planner.plan(fs.root)

        planner.apply(plan)

        val expected = LocalDateTime.of(2017, 4, 25, 15, 26, 2).atZone(ZoneId.systemDefault()).toInstant()
        assertEquals(expected, fs.readTimestamps(plan.fixes.single().entry).modified)
    }

    @Test
    fun `apply records the dates before and after each write`() {
        val fs = FakeFileSystemRepository()
        val photo = fs.addFile(fs.root, "IMG_20170425_152602.jpg", ByteArray(7))
        fs.writeTimestamps(photo, FileTimestamps(created = DAY, modified = DAY))
        val planner = DatesPlanner(fs, FakeMediaMetadataReader())
        val control = RecordingJobControl()

        planner.apply(planner.plan(fs.root), ZoneOffset.UTC, control)

        val set = LocalDateTime.of(2017, 4, 25, 15, 26, 2).toInstant(ZoneOffset.UTC)
        assertEquals(
            listOf(
                FileRecord(
                    "IMG_20170425_152602.jpg",
                    FileResult.Done,
                    before = FileState(7, DAY, DAY, name = "IMG_20170425_152602.jpg"),
                    after = FileState(7, set, set, name = "IMG_20170425_152602.jpg"),
                ),
            ),
            control.files,
        )
    }

    @Test
    fun `a write that fails is recorded and the next file still gets its date`() {
        val inner = FakeFileSystemRepository()
        twoFixes(inner)
        val fs = FirstTimestampWriteFails(inner)
        val planner = DatesPlanner(fs, FakeMediaMetadataReader())
        val control = RecordingJobControl()

        val fixed = planner.apply(planner.plan(inner.root), ZoneOffset.UTC, control)

        assertEquals(1, fixed)
        assertEquals(listOf(FileResult.Failed, FileResult.Done), control.files.map { it.result })
        val failed = control.files.first()
        assertEquals("locked", failed.message)
        assertNull(failed.after)
        assertNotNull(failed.before)
        assertEquals(1, inner.list(inner.root).count { inner.readTimestamps(it.handle).modified != null })
    }
}
