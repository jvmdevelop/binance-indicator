package com.jvmd.binance_indicator.settings

object TickContent {
    const val DEFAULT = "BTCUSDT: 0.01 0.1 1 10 50 100"

    private val NUMBER = Regex("""\d+(\.\d+)?""")
    private val SYMBOL = Regex("""[A-Z0-9]{3,30}""")
    private val SEPARATOR = Regex("""[\s,;:]+""")

    fun parse(text: String): List<PairConfig> {
        val lines = text.lines().map(String::trim).filter(String::isNotEmpty)
        if (lines.isEmpty()) throw TickContentException.Empty()
        return lines.flatMap(::parseLine)
            .groupBy(PairConfig::symbol, PairConfig::ticks)
            .map { (symbol, ticks) -> PairConfig(symbol, ticks.flatten().distinct()) }
    }

    private fun parseLine(line: String): List<PairConfig> {
        val tokens = line.uppercase().replace("/", "").split(SEPARATOR).filter(String::isNotEmpty)
        val (ticks, symbols) = tokens.partition(NUMBER::matches)
        symbols.firstOrNull { !SYMBOL.matches(it) }?.let { throw TickContentException.UnknownToken(it) }
        if (symbols.isEmpty()) throw TickContentException.NoPair(line)
        if (ticks.isEmpty()) throw TickContentException.NoTicks(line)
        if (ticks.any { it.toDouble() <= 0 }) throw TickContentException.NonPositiveTick()
        return symbols.map { PairConfig(it, ticks) }
    }
}
