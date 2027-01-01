package app.frequencymobile.radio

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

/** All artists and songs here are invented. */
class TrackListTest {
    private val hour = 3_600_000L
    private fun read(text: String, duration: Long = hour) = parseTrackList(text, duration).map { it.startMs() / 1_000 to it.label() }

    @Test fun readsCommonLayouts() {
        val expected = listOf(0L to "Test Band – First", 200L to "Sample Duo – Second", 3_725L to "Demo Trio – Third")
        for (text in listOf(
            "Tracklist:\n0:00 Test Band - First\n3:20 Sample Duo - Second\n1:02:05 Demo Trio - Third\nThanks!",
            "1. Test Band – First (00:00)\n2. Sample Duo – Second (03:20)\n3. Demo Trio – Third (1:02:05)",
            "[0:00] Test Band | First\n[3:20] Sample Duo | Second\n[1:02:05] Demo Trio | Third",
            "01) 0:00 - 3:20 Test Band - First\n02) 3:20 - 1:02:05 Sample Duo - Second\n03) 1:02:05 - 1:06:00 \"Demo Trio - Third\"",
        )) assertEquals(text, expected, read(text, 2 * hour))
    }

    @Test fun keepsNumbersThatBelongToNames() {
        assertEquals(listOf("7 Tests – 99 Samples", "Demo – 1983", "Talk"),
            read("0:00 7 Tests - 99 Samples\n2:00 Demo - 1983\n4:00 Talk").map { it.second })
    }

    @Test fun removesQuotesInPairs() {
        assertEquals(listOf("Test Band – First", "Second by Sample Duo", "Third"),
            read("0:00 - 2:00 Test Band - \"First\"\n2:10 2. \"Second\" by Sample Duo\n4:00 “Third”").map { it.second })
    }

    @Test fun skipsASingleWrongTime() {
        val lines = (0..9).joinToString("\n") { if (it == 4) "0:30 Song x" else "${it * 3}:00 Song ${'a' + it}" }
        assertEquals(9, read(lines).size)
    }

    @Test fun rejectsListsThatCannotBeStartTimes() {
        assertTrue(read("Test Band - First 3:20\nSample Duo - Second 4:10\nDemo Trio - Third 2:55").isEmpty())
        assertTrue(read("0:00 A song\n3:00 B song\n1:10:00 C song").isEmpty())
        assertTrue(read("The best part is at 12:30").isEmpty())
        assertTrue(read("").isEmpty())
    }

    @Test fun prefersChaptersAndFallsBackToTheDescription() {
        val description = """"attributedDescription":{"content":"0:00 Text A\n1:00 Text B\n2:00 Text C"}"""
        fun marker(time: String, name: String) =
            """{"macroMarkersListItemRenderer":{"title":{"runs":[{"text":"$name"}]},"timeDescription":{"simpleText":"$time"}}}"""
        fun tracks(json: String) = tracksFrom(Json.parseToJsonElement(json).jsonObject, hour).map { it.label() }
        assertEquals(listOf("Text A", "Text B", "Text C"), tracks("{\"a\":[{$description}]}"))
        val markers = listOf(marker("0:00", "One"), marker("4:00", "Two"), marker("8:00", "Three"), marker("0:00", "One")).joinToString(",")
        assertEquals(listOf("One", "Two", "Three"), tracks("{\"a\":{$description},\"b\":[$markers]}"))
        assertTrue(tracks("{}").isEmpty())
    }
}
