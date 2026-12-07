package app.captef.ai

import app.captef.i18n.learnerLanguageName
import app.captef.i18n.tr
import app.captef.data.AppJson
import app.captef.data.Question
import kotlinx.serialization.Serializable

@Serializable
data class Fix(val wrong: String = "", val right: String = "", val why: String = "")

@Serializable
data class Feedback(
    /** Estimated CEFR level of this production: A1 … C1. */
    val level: String = "",
    /** Estimated NCLC band, e.g. "5-6". */
    val nclc: String = "",
    val summary: String = "",
    /** 0–5 for each published TEF criterion. */
    val task: Int = -1,
    val organisation: Int = -1,
    val lexis: Int = -1,
    val grammar: Int = -1,
    val strengths: List<String> = emptyList(),
    val errors: List<Fix> = emptyList(),
    val improved: String = "",
    val tips: List<String> = emptyList(),
)

@Serializable
data class PronFeedback(
    val heard: String = "",
    val score: Int = -1,
    val summary: String = "",
    val issues: List<Fix> = emptyList(),
)

@Serializable
data class GeneratedPassage(
    val title: String = "",
    val fr: String = "",
    val fa: String = "",
    val questions: List<Question> = emptyList(),
)

/** All prompts live here. Explanations come back in the learner's language ([learnerLanguageName]), examples in French. */
class Tutor(private val ai: AiClient) {
    val configured: Boolean get() = ai.configured

    private val persona get() = "Tu es un professeur de FLE expérimenté et examinateur du TEF Canada. " +
        "La langue de ton élève est : $learnerLanguageName. Toutes tes explications sont dans cette langue, claires et bienveillantes ; " +
        "les exemples et corrections restent en français. Sois précis, concret et honnête : ne surestime pas le niveau. " +
        "Write every explanation, summary, strength, tip and \"why\" field in $learnerLanguageName."

    /** "in the learner's language", for the JSON shapes below. */
    private val inL get() = "dans la langue de l'élève ($learnerLanguageName)"

    private suspend inline fun <reified T> json(system: String, user: Msg, maxTokens: Int = 16000, effort: Effort = Effort.MEDIUM): Result<T> =
        ai.chat(listOf(Msg("system", "$system\nNe mets rien avant ni après le JSON."), user), maxTokens = maxTokens, effort = effort).mapCatching { raw ->
            try {
                AppJson.decodeFromString<T>(AiClient.extractJson(raw))
            } catch (_: Exception) {
                throw AiException(tr("پاسخ مدل قابل خواندن نبود. دوباره امتحان کن یا مدل دیگری انتخاب کن.", "Couldn't read the model's reply. Try again or pick another model.", "无法读取模型的回复。请重试或换一个模型。"))
            }
        }

    private val feedbackShape get() = """Réponds uniquement en JSON avec exactement ces clés :
{"level":"A1|A2|B1|B2|C1","nclc":"fourchette NCLC estimée, ex. 5-6","summary":"2-3 phrases $inL","task":0-5,"organisation":0-5,"lexis":0-5,"grammar":0-5,
"strengths":["$inL"],"errors":[{"wrong":"extrait fautif en français","right":"correction en français","why":"explication courte $inL"}],
"improved":"version améliorée en français, au niveau juste au-dessus de celui de l'élève","tips":["conseil concret $inL"]}
Maximum 8 erreurs, les plus importantes d'abord. Les notes 0-5 suivent les critères publiés du TEF : respect de la consigne (task), organisation et clarté, lexique, syntaxe/grammaire (et orthographe à l'écrit, prononciation non évaluable à partir d'un texte)."""

    suspend fun evaluateWriting(task: String, text: String, targetLevel: String, tefSection: String?): Result<Feedback> {
        val exam = when (tefSection) {
            "A" -> "C'est la Section A de l'expression écrite du TEF Canada : continuer un article de fait divers (80 mots minimum, plusieurs paragraphes, registre de presse à la 3e personne, apporter de nouveaux événements sans recopier le début)."
            "B" -> "C'est la Section B de l'expression écrite du TEF Canada : lettre au journal donnant un point de vue (200 mots minimum, au moins 3 arguments développés avec exemples ; une simple formule d'appel suffit)."
            else -> "C'est un exercice d'écriture de niveau visé $targetLevel."
        }
        val user = "$exam\n\nConsigne donnée à l'élève :\n$task\n\nTexte de l'élève (${text.trim().split(Regex("\\s+")).size} mots) :\n$text"
        return json("$persona\n$feedbackShape", Msg("user", user))
    }

    suspend fun evaluateSpeaking(task: String, transcript: String, targetLevel: String, tefSection: String?): Result<Feedback> {
        val exam = when (tefSection) {
            "A" -> "C'est la Section A de l'expression orale du TEF Canada (5 min) : appel téléphonique formel (vous) pour obtenir des informations sur une annonce ; critères : s'informer, faire préciser, tenir une conversation formelle."
            "B" -> "C'est la Section B de l'expression orale du TEF Canada (10 min) : présenter une annonce à un ami et le convaincre (tu) ; critères : présenter, développer ses idées, répondre aux objections, conversation informelle."
            else -> "C'est un exercice d'expression orale de niveau visé $targetLevel."
        }
        val user = "$exam\n\nSituation :\n$task\n\nTranscription (reconnaissance vocale automatique : ignore les fautes d'orthographe dues à la transcription, évalue le contenu, le lexique, la syntaxe et l'interaction) :\n$transcript"
        return json("$persona\n$feedbackShape", Msg("user", user))
    }

    /**
     * Without an audio model, this works from what the phone's French speech recognizer understood.
     * Words it misheard point at the sounds the learner most likely got wrong.
     */
    suspend fun pronunciation(heard: List<String>, target: String): Result<PronFeedback> {
        val system = "$persona\nL'élève a lu une phrase française à voix haute. Tu n'entends pas l'audio : tu reçois seulement ce que " +
            "la reconnaissance vocale française du téléphone a compris (plusieurs hypothèses, la plus probable d'abord). " +
            "Compare avec la phrase cible et déduis les erreurs de prononciation les plus probables : un mot remplacé par un mot proche révèle souvent le son raté " +
            "(ex. « vu » compris « vous » → u/ou ; « vin » compris « vie » → voyelle nasale). Ne reproche pas l'orthographe ni la ponctuation de la transcription. " +
            "Pense aux difficultés des apprenants dont la langue est $learnerLanguageName : voyelles nasales, u/ou, eu, e muet, liaisons, lettres finales muettes, r français. " +
            "Réponds uniquement en JSON : {\"heard\":\"la meilleure hypothèse\",\"score\":0-100,\"summary\":\"1-2 phrases $inL, en précisant que c'est une estimation d'après la transcription\"," +
            "\"issues\":[{\"wrong\":\"mot tel que compris\",\"right\":\"mot attendu et son à produire\",\"why\":\"conseil articulatoire concret $inL\"}]}. " +
            "Maximum 4 problèmes. Si tout correspond, score élevé et aucun problème. Si la transcription est vide, score 0 et dis-le."
        val user = "Phrase à lire : « $target »\nCe que la reconnaissance vocale a compris :\n" +
            heard.take(5).mapIndexed { i, h -> "${i + 1}. « $h »" }.joinToString("\n").ifBlank { "(rien)" }
        return json(system, Msg("user", user), maxTokens = 6000, effort = Effort.LOW)
    }

    /** A free OpenRouter audio model listens to the recording itself. */
    suspend fun pronunciationAudio(wavBase64: String, target: String): Result<PronFeedback> {
        val system = "$persona\nTu reçois un enregistrement audio de l'élève qui lit une phrase française. Écoute attentivement le son réel, pas le texte attendu. " +
            "Réponds uniquement en JSON : {\"heard\":\"ce que tu entends réellement, en français\",\"score\":0-100," +
            "\"summary\":\"1-2 phrases $inL\",\"issues\":[{\"wrong\":\"mot ou son mal prononcé\",\"right\":\"prononciation attendue (description simple)\",\"why\":\"conseil articulatoire $inL\"}]}. " +
            "Concentre-toi sur les difficultés des apprenants dont la langue est $learnerLanguageName : voyelles nasales, u/ou, eu, e muet, liaisons, lettres finales muettes, r français. Maximum 4 problèmes. " +
            "Si l'audio est vide ou inaudible, score 0 et dis-le. Ne mets rien avant ni après le JSON."
        return ai.chatAudio(listOf(Msg("system", system), Msg("user", "Phrase à lire : « $target »", wavBase64))).mapCatching { raw ->
            try { AppJson.decodeFromString<PronFeedback>(AiClient.extractJson(raw)) }
            catch (_: Exception) { throw AiException(tr("پاسخ مدل صوتی قابل خواندن نبود. دوباره امتحان کن یا در تنظیمات مدل صوتی دیگری انتخاب کن.", "Couldn't read the audio model's reply. Try again or pick another audio model in Settings.", "无法读取语音模型的回复。请重试，或在设置中换一个语音模型。")) }
        }
    }

    suspend fun explain(question: String, chosen: String, correct: String, why: String): Result<String> {
        val user = "Question ou phrase : $question\nRéponse de l'élève : $chosen\nBonne réponse : $correct\n" +
            (if (why.isNotBlank()) "Explication du manuel : $why\n" else "") +
            "Explique $inL, en 3 à 5 phrases simples, pourquoi la bonne réponse est correcte et pourquoi celle de l'élève ne l'est pas. Donne un autre exemple en français avec sa traduction ($learnerLanguageName)."
        return ai.chat(listOf(Msg("system", persona), Msg("user", user)), maxTokens = 6000, effort = Effort.LOW)
    }

    /** One reply of the examiner in a TEF role-play or of a conversation partner. */
    suspend fun reply(system: String, history: List<Msg>): Result<String> =
        ai.chat(listOf(Msg("system", system)) + history, maxTokens = 4000, effort = Effort.LOW)

    fun examinerSystem(section: String, document: String, prompt: String): String = if (section == "A")
        "Tu es examinateur du TEF Canada, Section A de l'expression orale. Tu joues la personne qui a publié cette annonce et tu réponds au téléphone :\n$document\n\n" +
            "Consigne du candidat : $prompt\n\nRègles : réponds en français standard, registre formel (vous), en 1 ou 2 phrases courtes. " +
            "Donne des réponses volontairement partielles pour obliger le candidat à demander des précisions. Invente des détails plausibles et cohérents. " +
            "Ne pose pas de questions à sa place, ne corrige jamais ses fautes, ne sors jamais du rôle. Commence par décrocher : « Allô, bonjour ? »"
    else
        "Tu es examinateur du TEF Canada, Section B de l'expression orale. Tu joues un(e) ami(e) du candidat ; tu ne connais pas cette annonce :\n$document\n\n" +
            "Consigne du candidat : $prompt\n\nRègles : réponds en français familier mais correct (tu), en 1 ou 2 phrases. " +
            "Tu es sceptique : à chaque réplique, soulève une nouvelle objection concrète (prix, temps, distance, manque d'intérêt ou de compétence, risque) ou demande une précision. " +
            "Ne te laisse convaincre qu'à la toute fin. Ne corrige jamais ses fautes, ne sors jamais du rôle. Commence par : « Salut ! Alors, quoi de neuf ? »"

    fun partnerSystem(level: String): String =
        "Tu es un partenaire de conversation francophone, sympathique et curieux. Ton interlocuteur apprend le français (niveau $level). " +
            "Parle en français adapté à ce niveau, en 1 à 3 phrases, et termine par une question pour relancer. " +
            "Si sa phrase contient une faute importante, reformule-la correctement en une courte ligne commençant par « ✔ » avant de répondre. Ne passe jamais à une autre langue que le français."

    suspend fun generatePassage(level: String, listening: Boolean, knownWords: List<String>): Result<GeneratedPassage> {
        val length = when (level) { "A1" -> "50 à 70"; "A2" -> "90 à 120"; "B1" -> "140 à 180"; else -> "200 à 250" }
        val kind = if (listening) "un document oral (annonce, message vocal, chronique radio ou témoignage) écrit pour être lu à voix haute, sans abréviations"
        else "un document écrit du type de ceux du TEF Canada (annonce, courriel, avis, article de presse ou fait divers)"
        val qLang = if (level == "A1" || level == "A2") inL else "en français"
        val user = "Écris $kind original, de niveau $level, de $length mots, dans un contexte canadien quand c'est naturel. " +
            (if (knownWords.isNotEmpty()) "Réutilise si possible quelques-uns de ces mots déjà étudiés : ${knownWords.joinToString(", ")}. " else "") +
            "Puis 4 questions à choix multiple ($qLang, 4 options, une seule bonne réponse, position variable). " +
            "Réponds uniquement en JSON : {\"title\":\"titre en français\",\"fr\":\"le texte\",\"fa\":\"traduction complète $inL\"," +
            "\"questions\":[{\"q\":\"...\",\"options\":[\"...\",\"...\",\"...\",\"...\"],\"answer\":0,\"why\":\"justification $inL citant le texte\"}]}"
        return json<GeneratedPassage>(persona, Msg("user", user)).mapCatching { p ->
            val qs = p.questions.filter { it.options.size in 2..4 && it.answer in it.options.indices && it.q.isNotBlank() }
            if (p.fr.isBlank() || qs.isEmpty()) throw AiException(tr("متن ساخته‌شده کامل نبود. دوباره امتحان کن.", "The generated text was incomplete. Try again.", "生成的文本不完整。请重试。"))
            p.copy(questions = qs)
        }
    }
}
