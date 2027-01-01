package app.frequencymobile.radio

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Fewer entries are more likely to be a remark with a time in it than a list of songs. */
private const val MIN_TRACKS = 3
private const val MAX_LABEL = 120
private val timestamp = Regex("""(?<![\d:.])(?:(\d{1,2}):)?(\d{1,3}):([0-5]\d)(?![\d:])""")
private val numbering = Regex("""^\s*(?:#?\d{1,3}\s*[.)]|#\d{1,3}\b)\s*""")
// Android rejects a closing brace without a backslash, although Java on a computer accepts it.
private val brackets = Regex("""\(\s*\)|\[\s*\]|\{\s*\}""")
private val link = Regex("""https?://\S+""")
private val quotes = Regex("""["“”„]""")
private const val EDGE = " \t\u00a0-–—|:;,.•·*~>=→▶►_"
private val separator = Regex("""\s+[-–—|]\s+""")

/** Finds the songs of a recording in the answer to YouTube's "next" request. Chapters come first, as they are checked. */
internal fun tracksFrom(response: JsonObject, durationMs: Long): List<RadioDiscovery.Track> {
    val chapters = mutableListOf<RadioDiscovery.Track>()
    val texts = mutableListOf<String>()
    collect(response, chapters, texts, 0)
    val listed = plausible(chapters.distinctBy { it.startMs() }.sortedBy { it.startMs() }, durationMs)
    if (listed.isNotEmpty()) return listed
    return texts.distinct().map { parseTrackList(it, durationMs) }.maxByOrNull { it.size }.orEmpty()
}

private fun collect(element: JsonElement, chapters: MutableList<RadioDiscovery.Track>, texts: MutableList<String>, depth: Int) {
    if (depth > 60) return
    when (element) {
        is JsonArray -> element.forEach { collect(it, chapters, texts, depth + 1) }
        is JsonObject -> for ((key, value) in element) {
            when (key) {
                "chapterRenderer" -> (value as? JsonObject)?.let { chapter ->
                    add(chapters, (chapter["timeRangeStartMillis"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull(), chapter.label("title"))
                }
                "macroMarkersListItemRenderer" -> (value as? JsonObject)?.let { marker ->
                    add(chapters, seconds(marker.label("timeDescription"))?.times(1_000), marker.label("title"))
                }
                "attributedDescription", "attributedDescriptionBodyText" ->
                    ((value as? JsonObject)?.get("content") as? JsonPrimitive)?.contentOrNull?.let(texts::add)
                "description" -> (value as? JsonObject)?.let { element.label(key) }?.let(texts::add)
                else -> collect(value, chapters, texts, depth + 1)
            }
        }
        else -> Unit
    }
}

private fun add(chapters: MutableList<RadioDiscovery.Track>, startMs: Long?, title: String?) {
    val label = title?.let(::cleanLabel) ?: return
    if (startMs != null) chapters.add(RadioDiscovery.Track(startMs, label))
}

private fun JsonObject.label(key: String): String? {
    val value = get(key) as? JsonObject ?: return null
    return (value["simpleText"] as? JsonPrimitive)?.contentOrNull ?: (value["runs"] as? JsonArray)
        ?.mapNotNull { ((it as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull }?.joinToString("")
}

/** Reads lines such as "3. 12:40 Artist - Song" or "Artist - Song (12:40)". */
internal fun parseTrackList(text: String, durationMs: Long): List<RadioDiscovery.Track> {
    val tracks = text.lineSequence().mapNotNull { line ->
        val time = timestamp.find(line) ?: return@mapNotNull null
        val start = seconds(time.value) ?: return@mapNotNull null
        // A second time on the line is the end or the length of the song.
        cleanLabel(timestamp.replace(line, " "))?.let { RadioDiscovery.Track(start * 1_000, it) }
    }.toList()
    return plausible(tracks, durationMs)
}

private fun seconds(text: String?): Long? {
    val (hours, minutes, seconds) = timestamp.find(text ?: return null)?.destructured ?: return null
    return (hours.toLongOrNull() ?: 0) * 3_600 + minutes.toLong() * 60 + seconds.toLong()
}

private fun cleanLabel(raw: String): String? {
    var label = brackets.replace(quotes.replace(link.replace(raw, " "), ""), " ").trim { it in EDGE }
    label = numbering.replace(label, "").trim { it in EDGE }
    label = separator.replace(label, " – ").replace(Regex("""\s+"""), " ")
    return label.takeIf { it.any(Char::isLetter) }?.take(MAX_LABEL)?.trim()
}

/** The longest run of entries whose times rise. */
private fun ascending(tracks: List<RadioDiscovery.Track>): List<RadioDiscovery.Track> {
    if (tracks.size > 500) return emptyList()
    val length = IntArray(tracks.size) { 1 }
    val before = IntArray(tracks.size) { -1 }
    for (i in tracks.indices) for (j in 0 until i) {
        if (tracks[j].startMs() < tracks[i].startMs() && length[j] + 1 > length[i]) {
            length[i] = length[j] + 1
            before[i] = j
        }
    }
    val last = tracks.indices.maxByOrNull { length[it] } ?: return emptyList()
    return generateSequence(last) { before[it].takeIf { index -> index >= 0 } }.map { tracks[it] }.toList().asReversed()
}

/** Song lengths instead of start times, or a list of another recording, would show wrong names. */
private fun plausible(tracks: List<RadioDiscovery.Track>, durationMs: Long): List<RadioDiscovery.Track> {
    val ordered = ascending(tracks)
    // A mistyped time or two must not cost the whole list.
    if (ordered.size < MIN_TRACKS || ordered.size < tracks.size * .85f) return emptyList()
    if (durationMs > 0 && ordered.last().startMs() >= durationMs) return emptyList()
    return ordered
}
