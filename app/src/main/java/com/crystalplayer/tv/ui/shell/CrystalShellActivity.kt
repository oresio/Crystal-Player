package com.crystalplayer.tv.ui.shell
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crystalplayer.tv.R
import com.crystalplayer.tv.ui.catalog.MediaTrayAdapter
import com.crystalplayer.tv.xtream.MediaCatalogItem
class CrystalShellActivity:AppCompatActivity(){
 private lateinit var heroController:HeroBannerController
 private lateinit var trayAdapter:MediaTrayAdapter
 override fun onCreate(state:Bundle?){super.onCreate(state);setContentView(R.layout.activity_crystal_shell);BarGlassBlurHelper.applyCapsuleBlur(findViewById(R.id.ivNavCapsuleBlurBg));setupNavigation();setupTray();heroController=HeroBannerController(findViewById<ConstraintLayout>(R.id.heroBannerRoot),lifecycleScope);heroController.bind(HeroBannerUiModel("initial",getString(R.string.app_name),backdropLandscapeUrl=null));findViewById<View>(R.id.navHome).requestFocus()}
 private fun setupNavigation(){
  val tabs=listOf(findViewById<View>(R.id.navHome),findViewById<View>(R.id.navTv),findViewById<View>(R.id.navMovies),findViewById<View>(R.id.navSeries))
  tabs.forEachIndexed{i,v->v.isSelected=i==0;v.setOnFocusChangeListener{view,focus->view.animate().scaleX(if(focus)1.05f else 1f).scaleY(if(focus)1.05f else 1f).translationZ(if(focus)10f else 0f).setDuration(120L).start()};v.setOnClickListener{tabs.forEachIndexed{j,t->t.isSelected=j==i};onSectionSelected(i)}}
  findViewById<TextView>(R.id.btnSearch).setOnFocusChangeListener{v,focus->v.animate().scaleX(if(focus)1.05f else 1f).scaleY(if(focus)1.05f else 1f).setDuration(120L).start()}
 }
 private fun setupTray(){
  val container=findViewById<FrameLayout>(R.id.shellTrayContainer)
  val rv=RecyclerView(this).apply{layoutParams=FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,150.dp());layoutManager=LinearLayoutManager(this@CrystalShellActivity,RecyclerView.HORIZONTAL,false);clipChildren=false;clipToPadding=false;setPadding(4.dp(),4.dp(),4.dp(),8.dp());isFocusable=false}
  trayAdapter=MediaTrayAdapter(::bindHeroFromItem,::onItemPlay);rv.adapter=trayAdapter;container.addView(rv)
 }
 fun submitCatalogItems(items:List<MediaCatalogItem>){trayAdapter.submitList(items)}
 private fun bindHeroFromItem(item:MediaCatalogItem){heroController.bind(HeroBannerUiModel(item.id,item.title,item.overview,item.backdropLandscapeUrl,item.clearLogoUrl,item.year,item.genres,item.techBadge))}
 private fun onItemPlay(item:MediaCatalogItem){Toast.makeText(this,getString(R.string.media_play_not_ready),Toast.LENGTH_SHORT).show()}
 private fun onSectionSelected(index:Int){/* A ligação do catálogo Xtream será feita na etapa de dados. */}
 private fun Int.dp()=(this*resources.displayMetrics.density).toInt()
 override fun onDestroy(){if(::heroController.isInitialized)heroController.release();BarGlassBlurHelper.clearBlur(findViewById(R.id.ivNavCapsuleBlurBg));super.onDestroy()}
}