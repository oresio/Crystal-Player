package com.crystalplayer.tv.xtream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
class XtreamClient(private val connectTimeoutMs:Int=8000,private val readTimeoutMs:Int=12000){
 suspend fun fetchLiveStreams(c:XtreamCredentials)=fetchArray(c.playerApiUrl("get_live_streams")).mapNotNull{o->
  val id=o.optInt("stream_id",-1);if(id<=0)return@mapNotNull null
  MediaCatalogItem("live_"+id,id,MediaKind.LIVE,o.optString("name").ifBlank{"Canal "+id},genres=o.optString("category_name").takeIf{it.isNotBlank()},techBadge="AO VIVO",backdropLandscapeUrl=pickLandscapeBackdrop(o),posterPortraitUrl=cleanUrl(o.optString("stream_icon")),streamUrl=streamUrl(c,"live",id.toString(),"ts"))
 }
 suspend fun fetchVodStreams(c:XtreamCredentials)=fetchArray(c.playerApiUrl("get_vod_streams")).mapNotNull{o->
  val id=o.optInt("stream_id",-1);if(id<=0)return@mapNotNull null
  val ext=o.optString("container_extension").ifBlank{"mp4"}.filter{it.isLetterOrDigit()}.ifBlank{"mp4"}
  MediaCatalogItem("vod_"+id,id,MediaKind.VOD,o.optString("name").ifBlank{"Filme "+id},year=o.optString("year").takeIf{it.isNotBlank()},genres=o.optString("genre").takeIf{it.isNotBlank()},techBadge=ext.uppercase(),backdropLandscapeUrl=pickLandscapeBackdrop(o),posterPortraitUrl=cleanUrl(o.optString("stream_icon")),streamUrl=streamUrl(c,"movie",id.toString(),ext))
 }
 suspend fun fetchSeries(c:XtreamCredentials)=fetchArray(c.playerApiUrl("get_series")).mapNotNull{o->
  val id=o.optInt("series_id",-1);if(id<=0)return@mapNotNull null
  MediaCatalogItem("series_"+id,id,MediaKind.SERIES,o.optString("name").ifBlank{"Série "+id},overview=o.optString("plot").takeIf{it.isNotBlank()},year=o.optString("releaseDate").take(4).takeIf{it.length==4},genres=o.optString("genre").takeIf{it.isNotBlank()},backdropLandscapeUrl=pickLandscapeBackdrop(o),posterPortraitUrl=cleanUrl(o.optString("cover")),streamUrl="")
 }
 private fun streamUrl(c:XtreamCredentials,type:String,id:String,ext:String)=c.baseUrl()+"/"+type+"/"+c.streamPathSegment(c.username)+"/"+c.streamPathSegment(c.password)+"/"+id+"."+ext
 private fun pickLandscapeBackdrop(o:JSONObject):String?{
  for(v in listOf(o.opt("backdrop_path"),o.opt("backdrop"))){
   val list=when(v){is JSONArray->(0 until v.length()).map{v.optString(it)};is String->{val s=v.trim();if(s.startsWith("["))runCatching{JSONArray(s)}.getOrNull()?.let{a->(0 until a.length()).map{a.optString(it)}}.orEmpty() else listOf(s)};else->emptyList()}
   list.firstNotNullOfOrNull(::cleanUrl)?.let{return it}
  };return null
 }
 private fun cleanUrl(raw:String?):String?{
  val s=raw?.trim()?.takeIf{it.isNotEmpty()&&it!="[]"&&it!="null"&&!it.startsWith("data:")}?:return null
  val l=s.lowercase();if(l.contains("poster")||l.contains("portrait")||l.contains("cover_vertical"))return null
  return runCatching{URL(s)}.getOrNull()?.let{u->s.takeIf{u.protocol=="http"||u.protocol=="https"}}
 }
 private suspend fun fetchArray(url:String):List<JSONObject> = withContext(Dispatchers.IO){
  val conn=(URL(url).openConnection() as HttpURLConnection).apply{connectTimeout=connectTimeoutMs;readTimeout=readTimeoutMs;requestMethod="GET";setRequestProperty("User-Agent","CrystalPlayer-TV/1.0");setRequestProperty("Accept","application/json")}
  try{if(conn.responseCode !in 200..299)return@withContext emptyList();val a=JSONArray(conn.inputStream.bufferedReader().use{it.readText()});List(a.length()){a.optJSONObject(it)}.filterNotNull()}catch(_:Exception){emptyList()}finally{conn.disconnect()}
 }
}