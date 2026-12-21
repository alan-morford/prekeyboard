package io.github.alan_morford.prekeyboard

import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File

/** Autocorrect, its undo, and the double-space period, on a plain string. */
class ComposerTest {

    private val text = StringBuilder()
    private var now = 10_000L
    private val field = object : Composer.Field {
        override fun before(n: Int): CharSequence = text.substring(Math.max(0, text.length - n))
        override fun delete(n: Int) { text.setLength(Math.max(0, text.length - n)) }
        override fun commit(s: String) { text.append(s) }
    }
    private val composer = Composer(field) { now }
    private val on = Composer.Rules(autocorrect = true, doubleSpacePeriod = true)
    private val off = Composer.Rules(autocorrect = false, doubleSpacePeriod = false)
    private val learned = ArrayList<String>()

    @Before fun setUp() {
        composer.corrector = File("src/main/assets/dictionary.txt").bufferedReader().useLines { Corrector(it) }
        File("src/main/assets/contractions.txt").bufferedReader().useLines { composer.corrector!!.loadContractions(it) }
        composer.onLearned = { learned += it }
    }

    private fun type(s: String, rules: Composer.Rules = on) {
        for (ch in s) { composer.type(ch.toString(), rules); now += 300 }
    }

    @Test fun correctsWhenTheWordEnds() {
        type("i dont think teh cat is here.")
        assertEquals("I don't think the cat is here. ", text.toString())
    }

    @Test fun punctuationBringsItsSpaceAndBackspaceTakesOnlyThat() {
        for (p in ",;:!?") {
            text.setLength(0); composer.reset()
            type("hello$p")
            assertEquals("hello$p ", text.toString())
            // Backspace takes the space, not the punctuation; the next one is ordinary.
            assertEquals(false, composer.backspace()); field.delete(1)
            assertEquals("hello$p", text.toString())
        }
        text.setLength(0); composer.reset()
        type("yes, no; maybe: fine! why? ")
        assertEquals("yes, no; maybe: fine! why? ", text.toString())
        // Punctuation after punctuation stays together, the space moving after it.
        text.setLength(0); composer.reset()
        type("what?!")
        assertEquals("what?! ", text.toString())
        type("..."); text.setLength(0); composer.reset()
        type("wait...")
        assertEquals("wait... ", text.toString())
    }

    @Test fun aPeriodInANumberGetsNoSpaceWhenTheFieldIsSlowToShowTheDigit() {
        // A field a key behind, as Chrome is when typing fast: it shows what was there before the last key.
        val shown = StringBuilder()
        val slow = object : Composer.Field {
            override fun before(n: Int): CharSequence = shown.substring(Math.max(0, shown.length - n))
            override fun delete(n: Int) { text.setLength(Math.max(0, text.length - n)) }
            override fun commit(s: String) { shown.setLength(0); shown.append(text); text.append(s) }
        }
        val c = Composer(slow) { now }
        for (ch in "1.4.5") { c.type(ch.toString(), on); now += 100 }
        assertEquals("1.4.5", text.toString())
    }

    @Test fun noSpaceAfterPunctuationInNumbersLinksAndOnItsOwn() {
        type("1,000 10:30 3.14 ")
        assertEquals("1,000 10:30 3.14 ", text.toString())
        text.setLength(0); composer.reset()
        type("https://a.com/x?y=1 ")
        assertEquals("https://a.com/x?y=1 ", text.toString())
        text.setLength(0); composer.reset()
        type(":)")
        assertEquals(":)", text.toString())
        // Not in a field that isn't for words.
        text.setLength(0); composer.reset()
        type("a,b", Composer.Rules(autocorrect = false, doubleSpacePeriod = false, prose = false))
        assertEquals("a,b", text.toString())
    }

    @Test fun nothingWhenSwitchedOff() {
        type("i dont think teh cat", off)
        assertEquals("i dont think teh cat", text.toString())
    }

    @Test fun backspaceUndoesWithoutLearning() {
        type("teh ")
        assertEquals("the ", text.toString())
        assertEquals(true, composer.backspace())
        assertEquals("teh ", text.toString())
        // Undone, not remembered: the owner may just have changed their mind.
        assertEquals(emptyList<String>(), learned)
        // So the same typo is corrected again, and can be undone again.
        type("teh ")
        assertEquals("teh the ", text.toString())
        assertEquals(true, composer.backspace())
        assertEquals("teh teh ", text.toString())
        // A second backspace is an ordinary one.
        assertEquals(false, composer.backspace())
    }

    @Test fun contractionsFromContext() {
        type("I think ill take a nap. ill be back, its fine. The dog wagged its tail ")
        assertEquals("I think I'll take a nap. I'll be back, it's fine. The dog wagged its tail ", text.toString())
    }

    @Test fun doubleSpacePeriod() {
        type("Hello")
        composer.type(" ", on); now += 200; composer.type(" ", on)
        assertEquals("Hello. ", text.toString())
        // Slow spaces stay spaces; so do spaces after punctuation.
        text.setLength(0); type("Hi"); composer.type(" ", on); now += 1500; composer.type(" ", on)
        assertEquals("Hi  ", text.toString())
        text.setLength(0); type("Hi."); composer.type(" ", on); now += 200; composer.type(" ", on)
        assertEquals("Hi.  ", text.toString())     // the period's own space absorbs the first
        text.setLength(0); type("Hello", off); composer.type(" ", off); now += 200; composer.type(" ", off)
        assertEquals("Hello  ", text.toString())
    }

    @Test fun leavesAddressesAndNumbersAlone() {
        type("mail teh@exmaple.com 3teh ")
        assertEquals("mail teh@exmaple.com 3teh ", text.toString())
    }

    @Test fun enterFinishesTheWord() {
        type("teh"); composer.beforeEnter(on)
        assertEquals("the", text.toString())
    }

    @Test fun swipedWordsSpaceThemselvesAndBackspaceTakesTheWord() {
        type("Hello")
        composer.swipe("world", on); composer.swipe("again", on)
        assertEquals("Hello world again ", text.toString())
        assertEquals(true, composer.backspace())          // the word and its space
        assertEquals("Hello world ", text.toString())
        type("!")                                        // world's own space is still the swipe's
        assertEquals("Hello world! ", text.toString())
        // At the start of the text, or after a space or an opening bracket: no space in front.
        text.setLength(0); composer.reset()
        composer.swipe("one", on); type("("); composer.swipe("two", on)
        assertEquals("one (two ", text.toString())
    }

    @Test fun typingAndSwipingMixWithoutLosingSpaces() {
        composer.swipe("Going", on); type("to"); composer.swipe("town", on)
        assertEquals("Going to town ", text.toString())
        // A space out of habit after a swipe is absorbed, not doubled.
        text.setLength(0); composer.reset()
        composer.swipe("Going", on); type(" to")
        assertEquals("Going to", text.toString())
    }

    @Test fun aPeriodAfterASwipeLandsOnTheWord() {
        type("See you"); composer.swipe("soon", on); type(".")
        assertEquals("See you soon. ", text.toString())
        type("?")
        assertEquals("See you soon.? ", text.toString())
    }

    @Test fun backspaceAfterASwipeTakesItsLeadingSpaceToo() {
        type("Hello"); composer.swipe("world", on)
        assertEquals("Hello world ", text.toString())
        assertEquals(true, composer.backspace())
        assertEquals("Hello", text.toString())
    }

    @Test fun aLoneIIsCapitalisedWhenASwipeFollowsIt() {
        type("i"); composer.swipe("think", on)
        assertEquals("I think ", text.toString())
        text.setLength(0); composer.reset()
        type("so i"); composer.swipe("went", on)
        assertEquals("so I went ", text.toString())
    }

    @Test fun aPeriodBringsASpaceThatBackspaceTakesAlone() {
        type("The end.")
        assertEquals("The end. ", text.toString())
        assertEquals(false, composer.backspace())         // an ordinary backspace: the space
        text.setLength(text.length - 1)
        assertEquals("The end.", text.toString())
        assertEquals(false, composer.backspace())
        // Not after a number, at a word's start, or in a field that isn't prose.
        text.setLength(0); composer.reset()
        type("pi is 3.14 .net")
        assertEquals("pi is 3.14 .net", text.toString())
        text.setLength(0); composer.reset()
        val url = Composer.Rules(autocorrect = false, doubleSpacePeriod = false, prose = false)
        type("example.com", url)
        assertEquals("example.com", text.toString())
        // Return doesn't leave it trailing; "..." stays together.
        text.setLength(0); composer.reset()
        type("mail me@site.com or www.site.org/a.b ")
        assertEquals("mail me@site.com or www.site.org/a.b ", text.toString())
        text.setLength(0); composer.reset()
        type("Wait..."); assertEquals("Wait... ", text.toString())
        composer.beforeEnter(on); assertEquals("Wait...", text.toString())
    }

    @Test fun punctuationAfterATypedSpaceSnapsToTheWord() {
        type("Wait ,")
        assertEquals("Wait, ", text.toString())
        type(" so")                                    // the moved space absorbs a habitual one
        assertEquals("Wait, so", text.toString())
        text.setLength(0); composer.reset()
        type("Really ?"); assertEquals("Really? ", text.toString())
        text.setLength(0); composer.reset()
        type("The end ."); assertEquals("The end. ", text.toString())
        // After a corrected word, and after a picked one.
        text.setLength(0); composer.reset()
        type("teh !"); assertEquals("the! ", text.toString())
        text.setLength(0); composer.reset()
        type("I like teh"); composer.pick("the", learn = false); type(",")
        assertEquals("I like the, ", text.toString())
        // Only straight after the space: not once something else came between.
        text.setLength(0); composer.reset()
        type("a "); composer.forget(); type(",")
        assertEquals("a ,", text.toString())
        text.setLength(0); composer.reset()
        type("so "); now += 1500; type(" ,"); assertEquals("so  ,", text.toString())
        // A period after a number and a space starts a number or a name (3 .5, 3.14 .net).
        text.setLength(0); composer.reset()
        type("3 ."); assertEquals("3 .", text.toString())
    }

    @Test fun emoticonsAfterASpaceStayTogether() {
        for (e in listOf(":)", ":(", ";)", ";-)", ":-(", ":'(", ":/", ":*", ":|", ":-P", ":'D")) {
            text.setLength(0); composer.reset()
            type("hi $e")
            assertEquals("hi $e", text.toString())
        }
        // A face's letter could start a word: it's a face once what follows ends it.
        for (e in listOf(":D", ":P", ":p", ":O", ":o", ":3", ";P", ";D")) {
            text.setLength(0); composer.reset()
            type("hi $e")
            assertEquals("hi${e[0]} ${e[1]}", text.toString())
            type(" there")
            assertEquals("hi $e there", text.toString())
        }
        text.setLength(0); composer.reset()
        type("hi :D!"); assertEquals("hi :D! ", text.toString())
        text.setLength(0); composer.reset()
        type("hi :P"); composer.beforeEnter(on); assertEquals("hi :P", text.toString())
        text.setLength(0); composer.reset()
        type("a :b"); assertEquals("a: b", text.toString())
        type("ook"); assertEquals("a: book", text.toString())
        text.setLength(0); composer.reset()
        type("Note : Do it"); assertEquals("Note: Do it", text.toString())
        // It goes on as typed, and the colon still snaps when a word follows.
        text.setLength(0); composer.reset()
        type("hi :) there"); assertEquals("hi :) there", text.toString())
        text.setLength(0); composer.reset()
        type("Note : see"); assertEquals("Note: see", text.toString())
        // Glued to a word, only a closing mark: "hi:)", but "Note: (see)" and "Note: Do".
        text.setLength(0); composer.reset()
        type("hi:)"); assertEquals("hi:)", text.toString())
        text.setLength(0); composer.reset()
        type("Note:(see) Do: Done"); assertEquals("Note: (see) Do: Done", text.toString())
        // After a symbol, any: ">:(".
        text.setLength(0); composer.reset()
        type("grr >:("); assertEquals("grr >:(", text.toString())
        // A space typed on the colon's own is absorbed as before; then it's no emoticon.
        text.setLength(0); composer.reset()
        type("Note: (see)"); assertEquals("Note: (see)", text.toString())
    }

    @Test fun aFaceOffersItsEmojiAndPickingItReplacesTheFace() {
        type("hi :)")
        assertEquals("🙂", composer.face()?.emoji)
        composer.pickFace(composer.face()!!); assertEquals("hi 🙂 ", text.toString())
        // With its space after it, and glued to a word.
        text.setLength(0); composer.reset()
        type("ok ;) "); assertEquals("😉", composer.face()?.emoji)
        text.setLength(0); composer.reset()
        type("hi:)"); assertEquals("🙂", composer.face()?.emoji)
        text.setLength(0); composer.reset()
        type("love <3"); assertEquals("❤️", composer.face()?.emoji)
        // A face's letter still waiting: its emoji, put where the face would go.
        text.setLength(0); composer.reset()
        type("hi :D"); assertEquals("hi: D", text.toString())
        composer.pickFace(composer.face()!!); assertEquals("hi 😃 ", text.toString())
        // Not in a link, a word or a number.
        for (t in listOf("https:/", "hi", "10:30", "XDR", "a: bo")) {
            text.setLength(0); composer.reset()
            type(t); assertEquals(t, null, composer.face())
        }
    }

    @Test fun pickingFromTheBar() {
        type("I like teh")
        assertEquals("teh", composer.currentWord())
        composer.pick("the", learn = false)
        assertEquals("I like the ", text.toString())
        composer.type(" ", on)                     // a quick space after a pick: the period
        assertEquals("I like the. ", text.toString())

        // After a swipe, a pick swaps the swiped word.
        text.setLength(0); composer.reset()
        composer.swipe("in", on); composer.pick("on", learn = false)
        assertEquals("on ", text.toString())
        assertEquals("on", composer.swiped)

        // The word as typed, picked over its correction, is learned and kept from then on.
        text.setLength(0); composer.reset()
        type("Zorp"); composer.pick("Zorp", learn = true)
        assertEquals(listOf("zorp"), learned)       // a lone first capital: a sentence's start
        type("zorp ")
        assertEquals("Zorp zorp ", text.toString())

        // A word with capitals past its first letter keeps them, and its lower case gets them.
        text.setLength(0); composer.reset(); learned.clear()
        type("webOS"); composer.pick("webOS", learn = true)
        assertEquals(listOf("webOS"), learned)
        type("webos ")
        assertEquals("webOS webOS ", text.toString())
    }

    @Test fun currentWordOnlyAtAWordsEnd() {
        type("say hel")
        assertEquals("hel", composer.currentWord())
        type(" ")
        assertEquals("", composer.currentWord())
        type("mail@exa")
        assertEquals("", composer.currentWord())
    }

    @Test fun whatTheNextWordFollows() {
        assertEquals(NextWords.START, composer.nextContext())
        type("I want ")
        assertEquals("want", composer.nextContext())
        assertEquals(NextWords.START to "I", null.let { text.setLength(0); text.append("I "); composer.finishedPair() })
        text.setLength(0); text.append("I want")
        assertEquals(null, composer.nextContext())             // a word being typed
        text.setLength(0); text.append("Hi there. ")
        assertEquals(NextWords.START, composer.nextContext())
        assertEquals("hi" to "there", composer.finishedPair())
        text.setLength(0); text.append("Well, ")
        assertEquals(NextWords.COMMA, composer.nextContext())
        text.setLength(0); text.append("see www.site.com ")
        assertEquals(null, composer.nextContext())
        assertEquals(null, composer.finishedPair())
        text.setLength(0); text.append("I want")
        assertEquals(null, composer.finishedPair())            // not finished yet
    }

    @Test fun nextWords() {
        val nw = File("src/main/assets/next_words.txt").bufferedReader().useLines { NextWords(it) }
        assertEquals("to", nw.predict("want").first())
        assertEquals(true, "I" in nw.predict(NextWords.START))
        // The owner's habit, twice over, comes first.
        nw.learn("want", "pizza"); assertEquals(false, nw.predict("want").first() == "pizza")
        nw.learn("want", "pizza"); assertEquals("pizza", nw.predict("want").first())
        val again = NextWords(emptySequence()).apply { load(nw.save().lineSequence()) }
        assertEquals(listOf("pizza"), again.predict("want"))
    }

    @Test fun saysWhatItCorrectedAndWhere() {
        val seen = ArrayList<Pair<String, Int>>()
        composer.onCorrected = { _, w, tail -> seen += w to tail }
        type("teh ")
        assertEquals(listOf("the" to 1), seen)
        type("cta.")                              // the period brings its space: two after the word
        assertEquals("the cat. ", text.toString())
        assertEquals("cat" to 2, seen.last())
        type("dont")
        composer.swipe("know", on)                // the word before a swipe: the swipe's word and spaces after
        assertEquals("the cat. don't know ", text.toString())
        assertEquals("don't" to 6, seen.last())
        type("thsi")
        composer.beforeEnter(on)
        assertEquals("this" to 0, seen.last())
        type(" fine ")
        assertEquals(4, seen.size)                // a word that needed nothing says nothing
    }
}
