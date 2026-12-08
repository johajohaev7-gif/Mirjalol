package uz.mirjalol.app.ondevice

import android.content.Context

/** Serverdagi o'zbek tili to'plamining telefondagi nusxasi (assets/uz). */
class UzbekPack(val rules: String, val examples: List<Pair<String, String>>, private val corrections: List<Pair<String, String>>) {
    fun fix(text: String): String = corrections.fold(text) { acc, (wrong, right) -> acc.replace(wrong, right, ignoreCase = true) }

    companion object {
        private val PAIR = Regex("""^-\s*"(.+?)"\s*→\s*"(.+?)"\s*$""")

        fun parse(rules: String, examplesRaw: String): UzbekPack {
            val corrections = rules.lines().mapNotNull { PAIR.find(it.trim())?.destructured?.let { (a, b) -> a to b } }
            val examples = mutableListOf<Pair<String, String>>()
            var q: String? = null
            for (line in examplesRaw.lines().map { it.trim() }) {
                when {
                    line.startsWith("S:") -> q = line.drop(2).trim()
                    line.startsWith("J:") && q != null -> { examples += q!! to line.drop(2).trim(); q = null }
                }
            }
            return UzbekPack(rules.trim(), examples, corrections)
        }

        fun load(ctx: Context): UzbekPack = runCatching {
            parse(
                ctx.assets.open("uz/uz_til.md").bufferedReader().use { it.readText() },
                ctx.assets.open("uz/uz_namunalar.txt").bufferedReader().use { it.readText() },
            )
        }.getOrElse { UzbekPack("", emptyList(), emptyList()) }
    }
}
