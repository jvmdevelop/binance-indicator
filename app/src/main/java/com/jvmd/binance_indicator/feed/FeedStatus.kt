package com.jvmd.binance_indicator.feed

sealed interface FeedStatus {
    data object Connecting : FeedStatus
    data object Live : FeedStatus
    data object Resyncing : FeedStatus
    data object Reconnecting : FeedStatus
    data object Offline : FeedStatus
    data object UnknownPair : FeedStatus
    data object RateLimited : FeedStatus
    data object RegionBlocked : FeedStatus
    data class Rejected(val httpCode: Int) : FeedStatus
    data class ServerError(val httpCode: Int) : FeedStatus
}
