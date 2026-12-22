package com.crystalplayer.tv.ui.catalog
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.crystalplayer.tv.R
import com.crystalplayer.tv.xtream.MediaCatalogItem
class MediaTrayAdapter(private val onItemFocused:(MediaCatalogItem)->Unit,private val onItemPlay:(MediaCatalogItem)->Unit):RecyclerView.Adapter<MediaTrayAdapter.CardVH>(){
 private val items=mutableListOf<MediaCatalogItem>()
 fun submitList(list:List<MediaCatalogItem>){items.clear();items.addAll(list);notifyDataSetChanged()}
 override fun onCreateViewHolder(parent:ViewGroup,viewType:Int)=CardVH(LayoutInflater.from(parent.context).inflate(R.layout.item_crystal_media_card,parent,false))
 override fun onBindViewHolder(holder:CardVH,position:Int)=holder.bind(items[position])
 override fun getItemCount()=items.size
 inner class CardVH(v:View):RecyclerView.ViewHolder(v){
  private val image:ImageView=v.findViewById(R.id.ivCardArtwork);private val title:TextView=v.findViewById(R.id.tvCardTitle)
  fun bind(item:MediaCatalogItem){
   title.text=item.title;Glide.with(image).clear(image);image.setImageDrawable(null)
   val art=item.posterPortraitUrl?:item.backdropLandscapeUrl
   if(!art.isNullOrBlank())Glide.with(image).load(art).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC).dontAnimate().into(image)
   itemView.setOnFocusChangeListener{v,focus->v.animate().scaleX(if(focus)1.06f else 1f).scaleY(if(focus)1.06f else 1f).translationZ(if(focus)12f else 0f).setDuration(120L).start();if(focus)onItemFocused(item)}
   itemView.setOnClickListener{onItemPlay(item)}
  }
 }
}