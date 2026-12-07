package app.captef.data

import app.captef.domain.TextUtil
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Loads the course from the bundled resources (or any other source in tests) and indexes it by
 * card id. [read] receives a path such as "content/course.json" and returns the file's text.
 */
class ContentRepo(private val read: suspend (String) -> String) {
    private val lock = Mutex()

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

    /** The folder the course was loaded from: "content" (Persian) or "content-en", "content-zh". */
    var dir: String = ""
        private set

    private suspend inline fun <T> optional(default: T, block: () -> T): T = try { block() } catch (_: Exception) { default }

    /**
     * Loads the course written for one language. Calling it again with another folder replaces
     * everything; card ids are built from the French text, so progress carries over.
     */
    suspend fun load(dir: String = "content") = lock.withLock {
        if (loaded && this.dir == dir) return@withLock
        unitMap.clear(); vocabIndex.clear(); phraseIndex.clear(); drillIndex.clear()
        val c = AppJson.decodeFromString(CourseIndex.serializer(), read("$dir/course.json"))
        for (level in c.levels) for (ref in level.units) {
            val u = optional<UnitContent?>(null) {
                AppJson.decodeFromString(UnitContent.serializer(), read("$dir/units/${ref.id}.json"))
            } ?: continue
            unitMap[u.id] = u
            for (v in u.vocab) vocabIndex.getOrPut(vocabId(v)) { u to v }
            for (p in u.phrases) phraseIndex.getOrPut(phraseId(p)) { u to p }
            u.grammar.forEachIndexed { gi, g ->
                g.drills.forEachIndexed { di, d -> drillIndex[drillId(u, gi, di)] = Triple(u, g, d) }
            }
        }
        tefGuide = optional(TefGuide()) { AppJson.decodeFromString(TefGuide.serializer(), read("$dir/tef/guide.json")) }
        tefCe = optional(TefBank()) { AppJson.decodeFromString(TefBank.serializer(), read("$dir/tef/ce.json")) }
        tefCo = optional(TefBank()) { AppJson.decodeFromString(TefBank.serializer(), read("$dir/tef/co.json")) }
        tefEe = optional(TefWritingBank()) { AppJson.decodeFromString(TefWritingBank.serializer(), read("$dir/tef/ee.json")) }
        tefEo = optional(TefSpeakingBank()) { AppJson.decodeFromString(TefSpeakingBank.serializer(), read("$dir/tef/eo.json")) }
        resources = optional(ResourceIndex()) { AppJson.decodeFromString(ResourceIndex.serializer(), read("$dir/resources.json")) }
        // Only keep units that actually exist, so a partially shipped course still works.
        this.dir = dir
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
