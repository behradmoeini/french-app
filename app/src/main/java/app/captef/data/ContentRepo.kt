package app.captef.data

import app.captef.domain.TextUtil
import java.io.InputStream

/** Loads the course from assets (or any other source in tests) and indexes it by card id. */
class ContentRepo(private val open: (String) -> InputStream) {
    lateinit var course: CourseIndex
        private set
    private val unitMap = LinkedHashMap<String, UnitContent>()
    val units: List<UnitContent> get() = unitMap.values.toList()

    var tefGuide = TefGuide(); private set
    var tefCe = TefBank(); private set
    var tefCo = TefBank(); private set
    var tefEe = TefWritingBank(); private set
    var tefEo = TefSpeakingBank(); private set
    var resources = ResourceIndex(); private set

    private val vocabIndex = HashMap<String, Pair<UnitContent, Vocab>>()
    private val phraseIndex = HashMap<String, Pair<UnitContent, Tri>>()
    private val drillIndex = HashMap<String, Triple<UnitContent, GrammarPoint, Drill>>()

    val loaded: Boolean get() = this::course.isInitialized

    private fun read(path: String): String = open(path).use { it.readBytes().toString(Charsets.UTF_8) }

    private inline fun <T> optional(default: T, block: () -> T): T = try { block() } catch (_: Exception) { default }

    @Synchronized
    fun load() {
        if (loaded) return
        val c = AppJson.decodeFromString(CourseIndex.serializer(), read("content/course.json"))
        for (level in c.levels) for (ref in level.units) {
            val u = optional<UnitContent?>(null) {
                AppJson.decodeFromString(UnitContent.serializer(), read("content/units/${ref.id}.json"))
            } ?: continue
            unitMap[u.id] = u
            for (v in u.vocab) vocabIndex.putIfAbsent(vocabId(v), u to v)
            for (p in u.phrases) phraseIndex.putIfAbsent(phraseId(p), u to p)
            u.grammar.forEachIndexed { gi, g ->
                g.drills.forEachIndexed { di, d -> drillIndex[drillId(u, gi, di)] = Triple(u, g, d) }
            }
        }
        tefGuide = optional(TefGuide()) { AppJson.decodeFromString(TefGuide.serializer(), read("content/tef/guide.json")) }
        tefCe = optional(TefBank()) { AppJson.decodeFromString(TefBank.serializer(), read("content/tef/ce.json")) }
        tefCo = optional(TefBank()) { AppJson.decodeFromString(TefBank.serializer(), read("content/tef/co.json")) }
        tefEe = optional(TefWritingBank()) { AppJson.decodeFromString(TefWritingBank.serializer(), read("content/tef/ee.json")) }
        tefEo = optional(TefSpeakingBank()) { AppJson.decodeFromString(TefSpeakingBank.serializer(), read("content/tef/eo.json")) }
        resources = optional(ResourceIndex()) { AppJson.decodeFromString(ResourceIndex.serializer(), read("content/resources.json")) }
        // Only keep units that actually exist, so a partially shipped course still works.
        course = c.copy(levels = c.levels.map { l -> l.copy(units = l.units.filter { it.id in unitMap }) }
            .filter { it.units.isNotEmpty() })
    }

    fun unit(id: String): UnitContent? = unitMap[id]
    fun levelOf(unitId: String): LevelInfo? = course.levels.firstOrNull { l -> l.units.any { it.id == unitId } }
    fun unitsOf(levelId: String): List<UnitContent> =
        course.levels.firstOrNull { it.id == levelId }?.units?.mapNotNull { unitMap[it.id] } ?: emptyList()

    fun vocab(cardId: String) = vocabIndex[cardId]
    fun phrase(cardId: String) = phraseIndex[cardId]
    fun drill(cardId: String) = drillIndex[cardId]

    companion object {
        fun vocabId(v: Vocab) = "v|" + TextUtil.normalize(v.fr)
        fun phraseId(p: Tri) = "p|" + TextUtil.normalize(p.fr)
        fun drillId(u: UnitContent, gi: Int, di: Int) = "d|${u.id}|$gi|$di"
    }
}
