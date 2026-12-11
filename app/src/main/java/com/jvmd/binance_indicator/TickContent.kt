package com.jvmd.binance_indicator

/** Пара и шаги группировки её стакана; шаг хранится строкой, как ввёл пользователь. */
data class PairConfig(val symbol: String, val ticks: List<String>)

object TickContent {
    const val DEFAULT = "BTCUSDT: 0.01 0.1 1 10 50 100"

    private val NUMBER = Regex("""\d+(\.\d+)?""")
    private val SYMBOL = Regex("""[A-Z0-9]{3,30}""")

    /** Формат: на строку одна или несколько пар и шаги. Бросает IllegalArgumentException с текстом для пользователя. */
    fun parse(text: String): List<PairConfig> {
        val result = LinkedHashMap<String, LinkedHashSet<String>>()
        for (line in text.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
            val tokens = line.uppercase().replace("/", "").split(Regex("""[\s,;:]+""")).filter { it.isNotEmpty() }
            val (ticks, symbols) = tokens.partition { NUMBER.matches(it) }
            symbols.firstOrNull { !SYMBOL.matches(it) }?.let { throw IllegalArgumentException("Не понял «$it»") }
            require(symbols.isNotEmpty()) { "Нет пары в строке «$line»" }
            require(ticks.isNotEmpty()) { "Нет шагов в строке «$line»" }
            require(ticks.all { it.toDouble() > 0 }) { "Шаг должен быть больше 0, дробь пишется через точку: 0.01" }
            for (s in symbols) result.getOrPut(s) { LinkedHashSet() }.addAll(ticks)
        }
        require(result.isNotEmpty()) { "Укажите хотя бы одну пару" }
        return result.map { PairConfig(it.key, it.value.toList()) }
    }
}
