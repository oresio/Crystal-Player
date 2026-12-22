package com.crystalplayer.tv.epg

data class EpgProgramme(
    val channelId: String,
    val title: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val description: String? = null
)

data class ChannelEpgNowNext(
    val current: EpgProgramme?,
    val next: EpgProgramme?
)
