package app.osprey.actions.visual

import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.jobs.RecordingJobControl
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.text.english
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualDupePlannerTest {

    @Test
    fun `plan decodes every file at the hash size, never at full resolution`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        reader.setFrame(fs.addFile(fs.root, "a.jpg"), noisePixelBuffer(seed = 1))
        reader.setFrame(fs.addFile(fs.root, "b.jpg"), noisePixelBuffer(seed = 2))

        VisualDupePlanner(fs, reader).plan(fs.root)

        assertEquals(listOf<Int?>(HASH_DECODE_MAX_SIDE, HASH_DECODE_MAX_SIDE), reader.requestedMaxSides)
    }

    @Test
    fun `plan groups near-identical images together`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        val a = fs.addFile(fs.root, "a.jpg")
        val b = fs.addFile(fs.root, "b.jpg")
        val different = fs.addFile(fs.root, "different.jpg")
        reader.setFrame(a, noisePixelBuffer(seed = 1))
        reader.setFrame(b, noisePixelBuffer(seed = 1))
        reader.setFrame(different, noisePixelBuffer(seed = 2))
        val planner = VisualDupePlanner(fs, reader)

        val plan = planner.plan(fs.root)

        assertEquals(1, plan.groups.size)
        assertEquals(setOf("a.jpg", "b.jpg"), plan.groups.single().map { it.name }.toSet())
    }

    @Test
    fun `plan orders group members heaviest-first`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        val small = fs.addFile(fs.root, "small.jpg", ByteArray(10))
        val large = fs.addFile(fs.root, "large.jpg", ByteArray(5000))
        reader.setFrame(small, noisePixelBuffer(seed = 1))
        reader.setFrame(large, noisePixelBuffer(seed = 1))
        val planner = VisualDupePlanner(fs, reader)

        val plan = planner.plan(fs.root)

        assertEquals(1, plan.groups.size)
        assertEquals("large.jpg", plan.groups.single().first().name)
    }

    @Test
    fun `plan ignores files inside a subfolder`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        val a = fs.addFile(fs.root, "a.jpg")
        reader.setFrame(a, noisePixelBuffer(seed = 1))
        val subfolder = fs.addFolder(fs.root, "extras")
        val b = fs.addFile(subfolder, "b.jpg")
        reader.setFrame(b, noisePixelBuffer(seed = 1))
        val planner = VisualDupePlanner(fs, reader)

        val plan = planner.plan(fs.root)

        assertEquals(emptyList<List<VisualDupeMember>>(), plan.groups)
    }

    @Test
    fun `plan never unions two files sharing the same burst id`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        val burst0 = fs.addFile(fs.root, "DSCPDC_0000_BURST1.JPG")
        val burst1 = fs.addFile(fs.root, "DSCPDC_0001_BURST1.JPG")
        val buffer = noisePixelBuffer(seed = 1)
        reader.setFrame(burst0, buffer)
        reader.setFrame(burst1, buffer)
        val planner = VisualDupePlanner(fs, reader)

        val plan = planner.plan(fs.root)

        // Visually identical but same burst id -- never clustered as a dup group.
        assertEquals(emptyList<List<VisualDupeMember>>(), plan.groups)
    }

    @Test
    fun `plan does not group a genuinely different shot of the same scene as a dupe`() {
        // Issue #26: a real "3 photos of the same scene seconds apart" case clustered as a
        // false-positive dupe group under the old, looser threshold. A small re-randomized
        // fraction of pixels stands in for that -- close enough to look similar, too far to be
        // the same capture re-exported.
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        val base = noisePixelBuffer(seed = 1)
        val a = fs.addFile(fs.root, "a.jpg")
        val b = fs.addFile(fs.root, "different_moment.jpg")
        reader.setFrame(a, base)
        reader.setFrame(b, perturbedPixelBuffer(base, seed = 42))
        val planner = VisualDupePlanner(fs, reader)

        val plan = planner.plan(fs.root)

        assertEquals(emptyList<List<VisualDupeMember>>(), plan.groups)
    }

    @Test
    fun `plan excludes singleton clusters`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        val a = fs.addFile(fs.root, "a.jpg")
        val b = fs.addFile(fs.root, "b.jpg")
        val c = fs.addFile(fs.root, "c.jpg")
        reader.setFrame(a, noisePixelBuffer(seed = 1))
        reader.setFrame(b, noisePixelBuffer(seed = 2))
        reader.setFrame(c, noisePixelBuffer(seed = 3))
        val planner = VisualDupePlanner(fs, reader)

        val plan = planner.plan(fs.root)

        assertEquals(emptyList<List<VisualDupeMember>>(), plan.groups)
    }

    @Test
    fun `describe logs a normal group with the heaviest kept`() {
        val fs = FakeFileSystemRepository()
        val planner = VisualDupePlanner(fs, FakeMediaMetadataReader())
        val a = VisualDupeMember(fs.addFile(fs.root, "a.jpg"), "a.jpg", 100)
        val b = VisualDupeMember(fs.addFile(fs.root, "b.jpg"), "b.jpg", 50)
        val plan = VisualDupePlan(groups = listOf(listOf(a, b)))
        val logs = mutableListOf<String>()

        val (groupCount, extraCount) = planner.describe(plan) { logs.add(it.english()) }

        assertEquals(1, groupCount)
        assertEquals(1, extraCount)
        assertTrue(logs.any { it.contains("keep=a.jpg") })
        assertTrue(logs.any { it.contains("~dup b.jpg") })
    }

    @Test
    fun `describe keeps every frame of a burst set`() {
        val fs = FakeFileSystemRepository()
        val planner = VisualDupePlanner(fs, FakeMediaMetadataReader())
        val burst1 = VisualDupeMember(fs.addFile(fs.root, "DSCPDC_0000_BURST1.JPG"), "DSCPDC_0000_BURST1.JPG", 100)
        val burst2 = VisualDupeMember(fs.addFile(fs.root, "DSCPDC_0001_BURST1.JPG"), "DSCPDC_0001_BURST1.JPG", 90)
        val other = VisualDupeMember(fs.addFile(fs.root, "DSC_0815.JPG"), "DSC_0815.JPG", 80)
        val plan = VisualDupePlan(groups = listOf(listOf(burst1, burst2, other)))
        val logs = mutableListOf<String>()

        val (groupCount, extraCount) = planner.describe(plan) { logs.add(it.english()) }

        assertEquals(1, groupCount)
        // Only the non-burst member counted as an extra.
        assertEquals(1, extraCount)
        assertTrue(logs.any { it.contains("BURST SET") })
        assertTrue(logs.any { it.contains("KEEP (burst frame)") })
        assertTrue(logs.any { it.contains("matches the burst") })
    }

    @Test
    fun `plan skips a file that cannot be decoded and still groups the others`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        reader.setFrame(fs.addFile(fs.root, "a.jpg"), noisePixelBuffer(seed = 1))
        reader.setFrame(fs.addFile(fs.root, "b.jpg"), noisePixelBuffer(seed = 1))
        fs.addFile(fs.root, "broken.jpg")

        val plan = VisualDupePlanner(fs, reader).plan(fs.root)

        assertEquals(3, reader.requestedMaxSides.size)
        assertEquals(setOf("a.jpg", "b.jpg"), plan.groups.single().map { it.name }.toSet())
    }

    @Test
    fun `plan groups look-alike frames of two different bursts`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        val buffer = noisePixelBuffer(seed = 1)
        reader.setFrame(fs.addFile(fs.root, "shot_BURST1.jpg"), buffer)
        reader.setFrame(fs.addFile(fs.root, "shot_BURST2.jpg"), buffer)

        val plan = VisualDupePlanner(fs, reader).plan(fs.root)

        assertEquals(1, plan.groups.size)
    }

    @Test
    fun `plan groups look-alike frames of a burst with a frame outside any burst`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        val buffer = noisePixelBuffer(seed = 1)
        reader.setFrame(fs.addFile(fs.root, "shot_BURST1.jpg"), buffer)
        reader.setFrame(fs.addFile(fs.root, "plain.jpg"), buffer)

        assertEquals(1, VisualDupePlanner(fs, reader).plan(fs.root).groups.size)
    }

    @Test
    fun `plan reads videos in any letter case and ignores other files`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        val buffer = noisePixelBuffer(seed = 1)
        reader.setFrame(fs.addFile(fs.root, "clip.MP4"), buffer)
        reader.setFrame(fs.addFile(fs.root, "clip2.mp4"), buffer)
        reader.setFrame(fs.addFile(fs.root, "notes.txt"), buffer)

        val plan = VisualDupePlanner(fs, reader).plan(fs.root)

        assertEquals(2, reader.requestedMaxSides.size)
        assertEquals(setOf("clip.MP4", "clip2.mp4"), plan.groups.single().map { it.name }.toSet())
    }

    @Test
    fun `plan reports each image it decodes`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        reader.setFrame(fs.addFile(fs.root, "a.jpg"), noisePixelBuffer(seed = 1))
        reader.setFrame(fs.addFile(fs.root, "b.jpg"), noisePixelBuffer(seed = 1))
        fs.addFile(fs.root, "notes.txt")
        val control = RecordingJobControl()

        VisualDupePlanner(fs, reader).plan(fs.root, control = control)

        assertEquals(listOf("a.jpg", "b.jpg"), control.reports.map { it.current })
        assertEquals(setOf(2), control.reports.map { it.total }.toSet())
    }

    @Test
    fun `a scan stopped before every image was decoded plans nothing`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        reader.setFrame(fs.addFile(fs.root, "a.jpg"), noisePixelBuffer(seed = 1))
        reader.setFrame(fs.addFile(fs.root, "b.jpg"), noisePixelBuffer(seed = 1))

        val plan = VisualDupePlanner(fs, reader).plan(fs.root, control = RecordingJobControl(stopAfterReports = 1))

        assertEquals(emptyList<List<VisualDupeMember>>(), plan.groups)
    }

    @Test
    fun `plan never unions two files of one burst, whatever the case of their names`() {
        for ((first, second) in listOf(
            "dscpdc_0000_burst1.jpg" to "dscpdc_0001_burst1.jpg",
            "DSCPDC_0000_BURST1.JPG" to "dscpdc_0001_burst1.jpg",
        )) {
            val fs = FakeFileSystemRepository()
            val reader = FakeMediaMetadataReader()
            val buffer = noisePixelBuffer(seed = 1)
            reader.setFrame(fs.addFile(fs.root, first), buffer)
            reader.setFrame(fs.addFile(fs.root, second), buffer)

            val plan = VisualDupePlanner(fs, reader).plan(fs.root)

            assertEquals("$first, $second", emptyList<List<VisualDupeMember>>(), plan.groups)
        }
    }

    @Test
    fun `describe keeps every frame of a lowercase burst set`() {
        val fs = FakeFileSystemRepository()
        val names = listOf("img_0000_burst1.jpg", "img_0001_burst1.jpg", "dsc_0815.jpg")
        val group = names.mapIndexed { i, name -> VisualDupeMember(fs.addFile(fs.root, name), name, 100L - i) }
        val logs = mutableListOf<String>()

        val (_, extraCount) = VisualDupePlanner(fs, FakeMediaMetadataReader())
            .describe(VisualDupePlan(groups = listOf(group))) { logs.add(it.english()) }

        assertEquals(1, extraCount)
        assertTrue(logs.any { it.contains("BURST SET, keeping all 2 frames") })
        assertTrue(logs.any { it.contains("KEEP (burst frame) img_0001_burst1.jpg") })
        assertTrue(logs.any { it.contains("~dup (matches the burst) dsc_0815.jpg") })
    }

    @Test
    fun `the plan names the files that gave no picture, whatever the number of workers`() {
        val fs = FakeFileSystemRepository()
        val reader = FakeMediaMetadataReader()
        reader.setFrame(fs.addFile(fs.root, "good.jpg"), noisePixelBuffer(seed = 1))
        listOf("zz.jpg", "broken.jpg", "clip.mp4").forEach { fs.addFile(fs.root, it) }
        fs.addFile(fs.root, "notes.txt")
        val threadSafe = object : app.osprey.media.MediaMetadataReader by reader {
            override fun decodeFrame(entry: app.osprey.filesystem.FileHandle, maxSide: Int?) =
                synchronized(reader) { reader.decodeFrame(entry, maxSide) }
        }

        for (workers in listOf(1, 3)) {
            val plan = VisualDupePlanner(fs, threadSafe, workers).plan(fs.root)

            assertEquals("$workers", listOf("broken.jpg", "clip.mp4", "zz.jpg"), plan.unreadable)
        }
    }

    @Test
    fun `a stopped scan names no file`() {
        val fs = FakeFileSystemRepository()
        listOf("a.jpg", "b.jpg").forEach { fs.addFile(fs.root, it) }

        val plan = VisualDupePlanner(fs, FakeMediaMetadataReader())
            .plan(fs.root, control = RecordingJobControl(stopAfterReports = 1))

        assertEquals(emptyList<String>(), plan.unreadable)
    }
}
