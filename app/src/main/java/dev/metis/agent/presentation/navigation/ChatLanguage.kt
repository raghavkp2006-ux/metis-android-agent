package dev.metis.agent.presentation.navigation

import java.util.Locale

/** Only social turns use spelling aliases. Command arguments keep their original spelling and case. */
internal object ChatLanguage {
    private val greeting = Regex(
        """^\s*h+(?:i+|e+y+|e+l+o+)(?=[\s,!?.:]|$)[\s,!?.:]*(?:metis(?=[\s,!?.:]|$)[\s,!?.:]*)?""",
        RegexOption.IGNORE_CASE,
    )
    private val separators = Regex("""[\s,!?.:]+""")
    private val gratitude = Regex("""(?:thanks+|thank you|thankyou|thx+|ty)(?: so much| a lot)?""")
    private val capabilities = Regex(
        """(?:what (?:can you|you can) (?:do(?: for me)?|help me with)|""" +
            """(?:tum |aap )?kya (?:kya )?kar sakt[ei] (?:ho|hain)|help)"""
    )
    private val edges = setOf("metis", "please", "pls")

    fun command(input: String): String = greeting.replaceFirst(input, "").ifBlank { input }

    fun key(input: String): String {
        val rest = greeting.replaceFirst(input, "")
        if (rest.isBlank() && greeting.containsMatchIn(input)) return "hi"
        val words = rest.lowercase(Locale.ROOT).replace('’', '\'').split(separators)
            .filter(String::isNotEmpty).dropWhile { it in edges }.dropLastWhile { it in edges }
        val phrase = words.joinToString(" ") {
            when (it) {
                "u" -> "you"
                "wat", "wht" -> "what"
                "thanx", "thnx" -> "thanks"
                else -> it
            }
        }
        return when {
            gratitude.matches(phrase) -> "thanks"
            capabilities.matches(phrase) -> "help"
            else -> phrase
        }
    }
}
