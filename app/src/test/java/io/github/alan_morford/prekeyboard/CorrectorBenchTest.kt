package io.github.alan_morford.prekeyboard

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Random

/**
 * How often autocorrect turns a typo back into the word meant, over made-up touch typos of the
 * dictionary's own words, drawn by how common they are. With LunaKeyboard's weights, brought over
 * on 2026-12-06, it fixed 89.1% (88.2% before), made 9.2% into the wrong word (10.1%) and left
 * 1.7%; the floor is a little under that. The typos come from a model of the keyboard the corrector already knows about,
 * so they favour it: real typing is not measured.
 */
class CorrectorBenchTest {

    private val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val offset = intArrayOf(0, 0, 1)

    private fun neighbours(c: Char): List<Char> {
        val r = rows.indexOfFirst { c in it }
        if (r < 0) return emptyList()
        val col = rows[r].indexOf(c) + offset[r]
        val out = ArrayList<Char>()
        for (rr in rows.indices) for ((i, d) in rows[rr].withIndex()) {
            if (d == c) continue
            if (Math.abs(rr - r) <= 1 && Math.abs(i + offset[rr] - col) <= 1) out += d
        }
        return out
    }

    /** One slip: the key next door most often, then a letter dropped, doubled, swapped or one too many. */
    private fun slip(w: String, rnd: Random): String {
        val i = rnd.nextInt(w.length)
        val p = rnd.nextFloat()
        return when {
            p < 0.5f -> neighbours(w[i]).takeIf { it.isNotEmpty() }?.let { w.substring(0, i) + it[rnd.nextInt(it.size)] + w.substring(i + 1) } ?: w
            p < 0.65f -> w.removeRange(i, i + 1)
            p < 0.75f -> w.substring(0, i + 1) + w[i] + w.substring(i + 1)
            p < 0.85f && i < w.length - 1 -> w.substring(0, i) + w[i + 1] + w[i] + w.substring(i + 2)
            else -> neighbours(w[i]).takeIf { it.isNotEmpty() }?.let { w.substring(0, i + 1) + it[rnd.nextInt(it.size)] + w.substring(i + 1) } ?: w
        }
    }

    @Test fun typosOfCommonWords() {
        CorrectorTest.load()
        val c = CorrectorTest.c
        val list = File("src/main/assets/dictionary.txt").bufferedReader().useLines { lines ->
            lines.filter { !it.startsWith("#") }.map { it.split('\t') }.filter { it.size == 2 }
                .map { it[0] to (it[1].trim().toIntOrNull() ?: 0) }
                .filter { (w, s) -> s >= 12 && w.length >= 3 && w.all { it in 'a'..'z' } }.toList()
        }
        // Drawn by how common: score is log2 of the count, so weight by 2^(score - 12).
        val weights = list.map { Math.pow(2.0, (it.second - 12).toDouble()) }
        val total = weights.sum()
        val rnd = Random(20261206)
        var fixed = 0; var wrong = 0; var left = 0; var n = 0
        while (n < 3000) {
            var x = rnd.nextDouble() * total
            var k = 0
            while (x > weights[k]) { x -= weights[k]; k++ }
            val word = list[k].first
            val typo = slip(word, rnd)
            if (typo == word || c.isKnown(typo)) continue
            n++
            when (c.correct(typo)) { word -> fixed++; null -> left++; else -> wrong++ }
        }
        println("typos: fixed ${fixed * 100.0 / n}%, wrong ${wrong * 100.0 / n}%, left ${left * 100.0 / n}%")
        assertTrue("fixed $fixed of $n", fixed * 100 >= FIXED_FLOOR * n)
    }

    private companion object {
        const val FIXED_FLOOR = 88
    }
}
