package app.osprey.text

import app.osprey.filesystem.FileHandle
import app.osprey.history.FileRecord
import app.osprey.history.RunRecord
import app.osprey.jobs.JobOutcome
import org.junit.Assert

/** The English texts, for tests that compare a message with the words it says. */
val ENGLISH: Texts = Texts.load(Language.ENGLISH)

/** The English words of this message. */
fun Message.english(): String = ENGLISH.render(this)

/** This outcome with its summary written in English. */
fun JobOutcome.english(): JobOutcome = copy(summary = Message.Text(summary.english()))

/** This record with its message written in English, so that two records can be compared by what they say. */
fun FileRecord.english(): FileRecord = copy(message = Message.Text(message.english()))

fun assertEquals(expected: String, actual: Message?) = Assert.assertEquals(expected, actual?.english())

fun assertEquals(expected: Message, actual: String?) = Assert.assertEquals(expected.english(), actual)

fun assertEquals(note: String, expected: Message, actual: String?) =
    Assert.assertEquals(note, expected.english(), actual)


@JvmName("assertMessageLists")
fun assertEquals(expected: List<String>, actual: List<Message>) =
    Assert.assertEquals(expected, actual.map { it.english() })

@JvmName("assertFileRecords")
fun assertEquals(expected: List<FileRecord>, actual: List<FileRecord>) =
    Assert.assertEquals(expected.map { it.english() }, actual.map { it.english() })

fun assertEquals(expected: FileRecord, actual: FileRecord) = Assert.assertEquals(expected.english(), actual.english())

@JvmName("assertMessageMaps")
fun assertEquals(expected: Map<FileHandle, String>, actual: Map<FileHandle, Message>) =
    Assert.assertEquals(expected, actual.mapValues { it.value.english() })

@JvmName("assertFileRecordSets")
fun assertEquals(expected: Set<FileRecord>, actual: Set<FileRecord>) =
    Assert.assertEquals(expected.map { it.english() }.toSet(), actual.map { it.english() }.toSet())

@JvmName("assertNamedFileRecords")
fun assertEquals(note: String, expected: List<FileRecord>, actual: List<FileRecord>) =
    Assert.assertEquals(note, expected.map { it.english() }, actual.map { it.english() })

/** This run with its texts written in English, so that two runs can be compared by what they say. */
fun RunRecord.english(): RunRecord = copy(
    action = Message.Text(action.english()),
    summary = Message.Text(summary.english()),
    files = files.map { it.english() },
)

@JvmName("assertRunRecords")
fun assertEquals(expected: RunRecord, actual: RunRecord) = Assert.assertEquals(expected.english(), actual.english())
