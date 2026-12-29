package app.osprey.android

import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.text.Language
import java.util.Locale
import org.junit.runner.Description
import org.junit.runner.notification.RunListener

/**
 * Makes every test start in English. A device set to another language keeps resetting the default language, and a
 * first run on it saves that language for the app the tests drive; the tests look for English texts. The tests of
 * the language itself choose theirs.
 */
class EnglishLocaleListener : RunListener() {
    override fun testStarted(description: Description) {
        Locale.setDefault(Locale.ENGLISH)
        val store = AndroidSettingsStore(InstrumentationRegistry.getInstrumentation().targetContext)
        val saved = store.load()
        if (saved.language != Language.ENGLISH) store.save(saved.withLanguage(Language.ENGLISH))
    }
}
