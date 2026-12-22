package com.crystalplayer.tv.data.xtream

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

object LiveChannelsSession {
    private val _channels = MutableStateFlow<List<XtreamLiveChannel>>(emptyList())
    val channels: StateFlow<List<XtreamLiveChannel>> = _channels.asStateFlow()
    private val epgMap = ConcurrentHashMap<String, XtreamEpgSummary>()

    fun updateChannels(list: List<XtreamLiveChannel>) {
        _channels.value = list.toList()
    }

    fun updateEpg(channelId: String, summary: XtreamEpgSummary) {
        epgMap[channelId] = summary
    }

    fun epgFor(channelId: String): XtreamEpgSummary? = epgMap[channelId]

    fun clear() {
        _channels.value = emptyList()
        epgMap.clear()
    }
}
