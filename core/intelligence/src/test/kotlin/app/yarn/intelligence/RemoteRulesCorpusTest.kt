package app.yarn.intelligence

import com.google.common.truth.Truth.assertWithMessage
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * The website's spam rules (tools/logos/spam_rules.json, written out as pack-rules.tsv by pack.py), checked
 * against the message corpus before they're published (tools/logos/publish.sh runs this): every rule is
 * well formed, and with them on no real message goes to Spam, on any sensitivity, with or without a DLT suffix.
 */
class RemoteRulesCorpusTest {
    private data class Row(val sender: String, val want: Set<Char>, val text: String)

    private fun lines(name: String) = javaClass.classLoader!!.getResourceAsStream(name)!!.bufferedReader().readLines()
        .filter { it.isNotBlank() && !it.startsWith("#") }

    private val defs = lines("pack-rules.tsv").map { line ->
        val f = line.split('\t')
        RemoteRules.Def(f[0], f.drop(6), f[1].toDouble(), f[2].toBoolean(), f[3].toBoolean(), f[4].toInt(), f[5])
    }

    private val rows = lines("sms-corpus.tsv").map { line ->
        val (sender, want, text) = line.split('\t', limit = 3)
        Row(sender, want.split('|').map { it.single() }.toSet(), text.replace("\\n", "\n"))
    }

    @Before fun on() = RemoteRules.set(defs)
    @After fun off() = RemoteRules.set(emptyList())

    private fun analyze(r: Row, analyzer: MessageAnalyzer) =
        analyzer.analyze(MessageInput(r.text, SenderInfo(r.sender.removePrefix("c:"), isContact = r.sender.startsWith("c:")), 1_790_000_000_000L))

    @Test fun everyRuleIsWellFormed() {
        val dropped = defs.filter { RemoteRules.check(it) == null }.map { it.id }
        assertWithMessage("rules the app would skip").that(dropped).isEmpty()
    }

    @Test fun noRealMessageGoesToSpam() {
        val suffix = Regex("-[STPG]$")
        val problems = mutableListOf<String>()
        for (sensitivity in SpamSensitivity.entries) {
            val analyzer = MessageAnalyzer(AnalyzerConfig(spamSensitivity = sensitivity))
            for (row in rows.filter { 'X' !in it.want }) {
                for (r in listOf(row, row.copy(sender = row.sender.replace(suffix, "")))) {
                    val a = analyze(r, analyzer)
                    if (a.spam.verdict.isFiltered) problems += "$sensitivity ${r.sender}: ${a.spam.reasons} — “${r.text.take(110).replace('\n', ' ')}”"
                }
            }
        }
        assertWithMessage("${problems.size} real messages filtered with the website's rules:\n" + problems.distinct().joinToString("\n"))
            .that(problems).isEmpty()
    }

    /** Not a check: how many corpus spam messages each rule hits, for whoever's tuning them. */
    @Test fun reportHits() {
        val analyzer = MessageAnalyzer()
        defs.forEach { d ->
            val reason = d.reason
            val hits = rows.count { 'X' in it.want && reason in analyze(it, analyzer).spam.reasons }
            println("rule ${d.id}: reason on $hits spam messages")
        }
    }
}
