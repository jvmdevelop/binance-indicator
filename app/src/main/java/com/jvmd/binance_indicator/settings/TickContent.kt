package com.jvmd.binance_indicator.settings

object TickContent {
    const val DEFAULT = "BTCUSDT: 0.01 0.1 1 10 50 100"
    const val FUTURES_PREFIX = "F:"

    private val NUMBER = Regex("""\d+(\.\d+)?""")
    private val SYMBOL = Regex("""[A-Z0-9]{3,30}""")
    private val SEPARATOR = Regex("""[\s,;:]+""")
    private val FUTURES_PREFIX_PATTERN = Regex("""(?<![A-Z0-9])F:\s*(?=[A-Z0-9])""")
    private const val FUTURES_MARK = "@"

    fun parse(text: String): List<PairConfig> {
        val lines = text.lines().map(String::trim).filter(String::isNotEmpty)
        if (lines.isEmpty()) throw TickContentException.Empty()
        return lines.flatMap(::parseLine)
            .groupBy({ it.symbol to it.market }, PairConfig::ticks)
            .map { (key, ticks) -> PairConfig(key.first, ticks.flatten().distinct(), key.second) }
    }

    private fun parseLine(line: String): List<PairConfig> {
        val tokens = line.uppercase()
            .replace("/", "")
            .replace(FUTURES_PREFIX_PATTERN, FUTURES_MARK)
            .split(SEPARATOR)
            .filter(String::isNotEmpty)
        val (ticks, symbols) = tokens.partition(NUMBER::matches)
        symbols.firstOrNull { !SYMBOL.matches(it.removePrefix(FUTURES_MARK)) }?.let {
            throw TickContentException.UnknownToken(it.replace(FUTURES_MARK, FUTURES_PREFIX))
        }
        if (symbols.isEmpty()) throw TickContentException.NoPair(line)
        if (ticks.isEmpty()) throw TickContentException.NoTicks(line)
        if (ticks.any { it.toDouble() <= 0 }) throw TickContentException.NonPositiveTick()
        return symbols.map(::pairConfig).map { it.copy(ticks = ticks) }
    }

    private fun pairConfig(token: String) =
        if (token.startsWith(FUTURES_MARK)) PairConfig(token.drop(1), emptyList(), Market.FUTURES)
        else PairConfig(token, emptyList())
}
