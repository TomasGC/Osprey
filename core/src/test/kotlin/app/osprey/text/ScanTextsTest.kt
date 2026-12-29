package app.osprey.text

import app.osprey.actions.MissingTool
import app.osprey.actions.dates.DatesPlan
import app.osprey.actions.dates.datesSummary
import app.osprey.actions.dedupe.DedupePlan
import app.osprey.actions.dedupe.dedupeSummary
import app.osprey.actions.displayName
import app.osprey.actions.logLinesOf
import app.osprey.actions.reorg.ReorgFailure
import app.osprey.actions.reorg.ReorgOperation
import app.osprey.actions.reorg.ReorgPlan
import app.osprey.actions.reorg.ReorgResult
import app.osprey.actions.reorg.reorgResultLines
import app.osprey.actions.reorg.reorgSummary
import app.osprey.actions.trash.TrashClearResult
import app.osprey.actions.trash.TrashFailure
import app.osprey.actions.trash.TrashResolveResult
import app.osprey.actions.trash.clearResultLines
import app.osprey.actions.trash.resolveResultLines
import app.osprey.media.MediaDateSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The words of the scan summaries, the scan lines and the result lines, written in each language (#218). */
class ScanTextsTest {

    private val french = Texts.load(Language.FRENCH)
    private val english = Texts.load(Language.ENGLISH)

    private val plan = ReorgPlan(
        items = emptyList(),
        alreadyInOutput = listOf("a"),
        duplicates = emptyList(),
        undated = listOf("b", "c"),
        unreachable = emptyList(),
        unreadable = listOf("d"),
    )

    @Test
    fun `a Reorg summary names each count in the language chosen`() {
        assertEquals(
            "count=0  copy=0  move=0  refile=0  already_in_output=1  duplicates=0  undated=2  unreadable=1  " +
                "unreachable=0",
            english.render(reorgSummary(plan)),
        )
        assertEquals(
            "nombre=0  copies=0  déplacés=0  reclassés=0  déjà_présents=1  doublons=0  sans_date=2  illisibles=1  " +
                "inaccessibles=0",
            french.render(reorgSummary(plan)),
        )
    }

    @Test
    fun `the other summaries are written in French too`() {
        assertEquals("nombre=0  illisibles=2", french.render(dedupeSummary(DedupePlan(emptyList(), listOf("a", "b")))))
        assertEquals(
            "nombre=0  corrigés_métadonnées=0  corrigés_nom=0  non_corrigeables=0  illisibles=0",
            french.render(datesSummary(DatesPlan(emptyList(), emptyList()))),
        )
    }

    @Test
    fun `a summary says what a missing tool left out, in French`() {
        val missing = MissingTool("ffprobe", listOf("a.mp4", "b.mp4"))

        val text = french.render(reorgSummary(plan.copy(missingTool = missing)))

        assertTrue(text, text.contains("2 vidéos ignorées"))
    }

    @Test
    fun `a line for a missing tool names the tool and the file`() {
        val line = logLinesOf(MissingTool("ffprobe", listOf("a.mp4"))).single()

        assertEquals("  NO FFPROBE a.mp4", english.render(line))
        assertEquals("  FFPROBE INTROUVABLE a.mp4", french.render(line))
    }

    @Test
    fun `an operation and a date source are words of the language`() {
        assertEquals("COPY", english.render(ReorgOperation.COPY.word))
        assertEquals("COPIE", french.render(ReorgOperation.COPY.word))
        assertEquals("DÉPLACE", french.render(ReorgOperation.MOVE.word))
        assertEquals("RECLASSE", french.render(ReorgOperation.REFILE.word))
        assertEquals("NOM DE FICHIER", french.render(displayName(MediaDateSource.FILENAME)))
        assertEquals("EXIF", french.render(displayName(MediaDateSource.EXIF)))
    }

    @Test
    fun `an applied Reorg says what it did, then each failure, in French`() {
        val result = ReorgResult(1, 2, 3, 4, listOf(ReorgFailure("a.jpg", "locked")), true)

        assertEquals(
            listOf(
                "  APPLIQUÉ copiés=1 déplacés=2 reclassés=3 à_la_corbeille=4 échecs=1",
                "  ARRÊTÉ avant la fin, comme demandé ; relancez l'analyse pour continuer",
                "  ÉCHEC a.jpg : locked (source conservée)",
            ),
            reorgResultLines(result).map(french::render),
        )
    }

    @Test
    fun `a stopped Trash action says how many files it left, in French`() {
        val settled = TrashResolveResult(1, listOf(TrashFailure("Trash/a.jpg", "taken")), 0, notHandled = 3)

        assertEquals(
            listOf(
                "  RÉGLÉS 1, échecs 1, dossiers vides supprimés 0",
                "  ARRÊTÉ avant la fin, comme demandé : 3 non traités, toujours dans la corbeille",
                "  ÉCHEC Trash/a.jpg : taken (toujours dans la corbeille)",
            ),
            resolveResultLines(settled).map(french::render),
        )
        assertEquals(
            "  SUPPRIMÉS 2, échecs 0, dossiers vides supprimés 1",
            french.render(clearResultLines(TrashClearResult(2, emptyList(), 1, false)).single()),
        )
    }
}
