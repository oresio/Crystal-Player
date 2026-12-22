package com.crystalplayer.tv.ui.shell
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.lifecycle.lifecycleScope
import com.crystalplayer.tv.R
class CrystalShellActivity:AppCompatActivity(){
 private lateinit var heroController:HeroBannerController
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState);setContentView(R.layout.activity_crystal_shell)
  BarGlassBlurHelper.applyCapsuleBlur(findViewById(R.id.ivNavCapsuleBlurBg))
  val tabs=listOf(findViewById<View>(R.id.navHome),findViewById<View>(R.id.navTv),findViewById<View>(R.id.navMovies),findViewById<View>(R.id.navSeries))
  tabs.forEachIndexed{index,view->
   view.isSelected=index==0
   view.setOnFocusChangeListener{v,focused->val scale=if(focused)1.05f else 1f;v.animate().scaleX(scale).scaleY(scale).translationZ(if(focused)10f else 0f).setDuration(120L).start()}
   view.setOnClickListener{tabs.forEachIndexed{i,item->item.isSelected=i==index};onSectionSelected(index)}
  }
  val search:TextView=findViewById(R.id.btnSearch)
  search.setOnFocusChangeListener{v,focused->val scale=if(focused)1.05f else 1f;v.animate().scaleX(scale).scaleY(scale).setDuration(120L).start()}
  heroController=HeroBannerController(findViewById<ConstraintLayout>(R.id.heroBannerRoot),lifecycleScope)
  heroController.bind(HeroBannerUiModel(id="initial",title="Crystal Player",backdropLandscapeUrl=null))
  findViewById<View>(R.id.navHome).requestFocus()
 }
 private fun onSectionSelected(index:Int){ /* Conteúdo das secções será ligado nas etapas seguintes. */ }
 override fun onDestroy(){if(::heroController.isInitialized)heroController.release();BarGlassBlurHelper.clearBlur(findViewById(R.id.ivNavCapsuleBlurBg));super.onDestroy()}
}