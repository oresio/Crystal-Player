package com.crystalplayer.tv.ui.shell
import android.content.Context
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import com.crystalplayer.tv.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

data class HeroBannerUiModel(val id:String,val title:String,val overview:String?=null,val backdropLandscapeUrl:String?=null,val clearLogoUrl:String?=null,val year:String?=null,val genres:String?=null,val techBadge:String?=null)
class HeroBannerController(private val root:ConstraintLayout,private val scope:CoroutineScope) {
 private val backdrop:ImageView=root.findViewById(R.id.ivHeroBackdrop)
 private val logo:ImageView=root.findViewById(R.id.ivHeroLogo)
 private val title:TextView=root.findViewById(R.id.tvHeroTitle)
 private val pills:LinearLayout=root.findViewById(R.id.layoutHeroMetaPills)
 private val year:TextView=root.findViewById(R.id.tvPillYear)
 private val genres:TextView=root.findViewById(R.id.tvPillGenres)
 private val tech:TextView=root.findViewById(R.id.tvPillTech)
 private val overview:TextView=root.findViewById(R.id.tvHeroOverview)
 private var verifyJob:Job?=null
 private var currentBackdrop:String?=null
 private var generation=0
 fun bind(model:HeroBannerUiModel) {
  val token=++generation
  verifyJob?.cancel()
  bindLogo(model.title,model.clearLogoUrl)
  bindText(year,model.year); bindText(genres,model.genres); bindText(tech,model.techBadge); bindText(overview,model.overview)
  pills.visibility=if(year.visibility==View.VISIBLE||genres.visibility==View.VISIBLE||tech.visibility==View.VISIBLE) View.VISIBLE else View.GONE
  val candidate=sanitizeLandscapeUrlOrNull(model.backdropLandscapeUrl)
  if(candidate==null){clearBackdropToNull();return}
  if(candidate==currentBackdrop&&backdrop.drawable!=null)return
  verifyJob=scope.launch {
   val valid=verifyLandscapeDimensionsOrNull(root.context,candidate)
   if(token!=generation)return@launch
   if(valid==null)clearBackdropToNull() else {
    currentBackdrop=valid
    Glide.with(backdrop.context).load(valid).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC).dontAnimate().into(backdrop)
   }
  }
 }
 fun clearBackdropToNull(){currentBackdrop=null;Glide.with(backdrop.context).clear(backdrop);backdrop.setImageDrawable(null)}
 fun release(){generation++;verifyJob?.cancel();verifyJob=null;clearBackdropToNull();Glide.with(logo.context).clear(logo);logo.setImageDrawable(null)}
 private fun bindLogo(text:String,url:String?) {
  val clean=url?.trim()?.takeIf{it.isNotEmpty()}
  if(clean==null){showTitle(text);return}
  logo.visibility=View.VISIBLE;title.visibility=View.GONE
  Glide.with(logo.context).load(clean).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
   .listener(object:RequestListener<Drawable>{
    override fun onLoadFailed(e:GlideException?,model:Any?,target:Target<Drawable>,isFirstResource:Boolean):Boolean { logo.post{showTitle(text)};return false }
    override fun onResourceReady(resource:Drawable,model:Any,target:Target<Drawable>,dataSource:DataSource,isFirstResource:Boolean):Boolean=false
   }).into(logo)
 }
 private fun showTitle(value:String){Glide.with(logo.context).clear(logo);logo.setImageDrawable(null);logo.visibility=View.GONE;title.visibility=View.VISIBLE;title.text=value}
 private fun bindText(view:TextView,value:String?){val clean=value?.trim()?.takeIf{it.isNotEmpty()};if(clean==null){view.visibility=View.GONE;view.text=null}else{view.visibility=View.VISIBLE;view.text=clean}}
 private fun sanitizeLandscapeUrlOrNull(url:String?):String? {
  val clean=url?.trim()?.takeIf{it.isNotEmpty()}?:return null
  val lower=clean.lowercase()
  return clean.takeUnless{lower.contains("poster")||lower.contains("portrait")||lower.contains("cover_vertical")}
 }
 private suspend fun verifyLandscapeDimensionsOrNull(context:Context,url:String):String?=withContext(Dispatchers.IO){
  try {
   val bitmap=Glide.with(context.applicationContext).asBitmap().load(url).submit(Target.SIZE_ORIGINAL,Target.SIZE_ORIGINAL).get()
   coroutineContext.ensureActive()
   if(bitmap.width>bitmap.height&&bitmap.width>=600)url else null
  } catch(cancelled:CancellationException){throw cancelled} catch(_:Exception){null}
 }
}