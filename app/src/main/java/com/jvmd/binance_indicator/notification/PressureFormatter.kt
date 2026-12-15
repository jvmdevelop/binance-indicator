package com.jvmd.binance_indicator.notification

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import com.jvmd.binance_indicator.R
import com.jvmd.binance_indicator.feed.FeedStatus
import com.jvmd.binance_indicator.feed.PairState
import com.jvmd.binance_indicator.feed.TickState
import com.jvmd.binance_indicator.orderbook.Pressure
import com.jvmd.binance_indicator.settings.Market
import com.jvmd.binance_indicator.settings.TickContent
import java.math.BigDecimal
import java.util.Locale
import kotlin.math.roundToInt

class PressureFormatter(private val context: Context) {
    fun title(pairs: List<PairState>): String =
        pairs.singleOrNull()?.let(::header) ?: context.getString(R.string.app_name)

    fun summary(pairs: List<PairState>): CharSequence = when (pairs.size) {
        0 -> context.getString(R.string.feed_connecting)
        1 -> compact(pairs.single())
        else -> pairs.joinSpanned(" | ", ::overview)
    }

    fun details(pairs: List<PairState>): CharSequence = when (pairs.size) {
        0 -> summary(pairs)
        1 -> pairs.single().let { pair -> statusText(pair.status) ?: pair.ticks.joinSpanned("\n", ::bar) }
        else -> pairs.joinSpanned("\n", ::section)
    }

    private fun header(pair: PairState): String {
        val price = pair.price ?: return name(pair)
        return "${name(pair)}  ${BigDecimal.valueOf(price).stripTrailingZeros().toPlainString()}"
    }

    private fun overview(pair: PairState): String {
        val pressure = pair.ticks.firstNotNullOfOrNull { it.pressure }
        return "${name(pair)} ${pressure?.let(::roundedPercent) ?: NO_DATA}"
    }

    private fun section(pair: PairState): CharSequence =
        SpannableStringBuilder()
            .appendStyled(header(pair), StyleSpan(Typeface.BOLD))
            .append('\n')
            .append(compact(pair))

    private fun compact(pair: PairState): CharSequence =
        statusText(pair.status) ?: pair.ticks.joinSpanned(" · ", ::tickPercent)

    private fun tickPercent(state: TickState): CharSequence {
        val text = SpannableStringBuilder("${state.tick}: ")
        val pressure = state.pressure ?: return text.append(NO_DATA)
        val color = if (pressure.buyPercent >= 50) BUY_COLOR else SELL_COLOR
        return text.appendColored(partialMark(pressure) + roundedPercent(pressure), color)
    }

    private fun bar(state: TickState): CharSequence {
        val text = SpannableStringBuilder("${state.tick}  ")
        val pressure = state.pressure ?: return text.append(NO_DATA)
        val buyCells = (pressure.buyPercent / 100 * BAR_CELLS).roundToInt()
        return text
            .appendColored("${partialMark(pressure)}B ${exactPercent(pressure.buyPercent)} ", BUY_COLOR)
            .appendColored(BUY_CELL.repeat(buyCells), BUY_COLOR)
            .appendColored(SELL_CELL.repeat(BAR_CELLS - buyCells), SELL_COLOR)
            .appendColored(" ${exactPercent(pressure.sellPercent)} S", SELL_COLOR)
    }

    private fun name(pair: PairState) = when (pair.market) {
        Market.SPOT -> pair.symbol
        Market.FUTURES -> TickContent.FUTURES_PREFIX + pair.symbol
    }

    private fun statusText(status: FeedStatus): String? = when (status) {
        FeedStatus.Live -> null
        FeedStatus.Connecting -> context.getString(R.string.feed_connecting)
        FeedStatus.Resyncing -> context.getString(R.string.feed_resyncing)
        FeedStatus.Reconnecting -> context.getString(R.string.feed_reconnecting)
        FeedStatus.Offline -> context.getString(R.string.feed_offline)
        FeedStatus.UnknownPair -> context.getString(R.string.feed_unknown_pair)
        FeedStatus.RateLimited -> context.getString(R.string.feed_rate_limited)
        FeedStatus.RegionBlocked -> context.getString(R.string.feed_region_blocked)
        is FeedStatus.Rejected -> context.getString(R.string.feed_rejected, status.httpCode)
        is FeedStatus.ServerError -> context.getString(R.string.feed_server_error, status.httpCode)
    }

    private fun partialMark(pressure: Pressure) = if (pressure.partial) "≈" else ""

    private fun roundedPercent(pressure: Pressure) = "${pressure.buyPercent.roundToInt()}%"

    private fun exactPercent(value: Double) = "%.2f%%".format(Locale.US, value)

    private fun <T> List<T>.joinSpanned(separator: String, transform: (T) -> CharSequence): CharSequence =
        joinTo(SpannableStringBuilder(), separator, transform = transform)

    private fun SpannableStringBuilder.appendColored(text: String, color: Int) =
        appendStyled(text, ForegroundColorSpan(color))

    private fun SpannableStringBuilder.appendStyled(text: String, style: Any): SpannableStringBuilder =
        append(text, style, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

    private companion object {
        const val NO_DATA = "—"
        const val BUY_CELL = "█"
        const val SELL_CELL = "░"
        const val BAR_CELLS = 10
        val BUY_COLOR = Color.rgb(0x0E, 0xCB, 0x81)
        val SELL_COLOR = Color.rgb(0xF6, 0x46, 0x5D)
    }
}
