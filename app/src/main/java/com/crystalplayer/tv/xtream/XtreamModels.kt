package com.crystalplayer.tv.xtream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
data class XtreamCredentials(val host:String,val username:String,val password:String){
 fun baseUrl()=host.trim().trimEnd('/')
 fun playerApiUrl(action:String,extraQuery:String=""):String{
  val q="username="+encode(username)+"&password="+encode(password)+"&action="+encode(action)
  val extra=extraQuery.trim().trimStart('&').takeIf{it.isNotEmpty()}?.let{"&"+it}.orEmpty()
  return baseUrl()+"/player_api.php?"+q+extra
 }
 fun streamPathSegment(value:String)=encode(value).replace("+","%20")
 private fun encode(value:String)=URLEncoder.encode(value,StandardCharsets.UTF_8.name())
}
enum class MediaKind{LIVE,VOD,SERIES}
data class MediaCatalogItem(val id:String,val streamId:Int,val kind:MediaKind,val title:String,val overview:String?=null,val year:String?=null,val genres:String?=null,val epgChannelId:String?=null,val techBadge:String?=null,val backdropLandscapeUrl:String?=null,val posterPortraitUrl:String?=null,val clearLogoUrl:String?=null,val streamUrl:String)
data class SeriesEpisode(
    val id: Int,
    val season: Int,
    val episodeNum: Int,
    val title: String,
    val containerExtension: String
)

data class SeriesSeason(
    val season: Int,
    val episodes: List<SeriesEpisode>
)

data class SeriesInfo(
    val seriesId: Int,
    val seasons: List<SeriesSeason>
)
