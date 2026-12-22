package com.crystalplayer.tv.ui.shell
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.View
object BarGlassBlurHelper {
 fun applyCapsuleBlur(target: View, radiusPx: Float = 18f) {
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) target.setRenderEffect(RenderEffect.createBlurEffect(radiusPx,radiusPx,Shader.TileMode.CLAMP))
  else target.setLayerType(View.LAYER_TYPE_HARDWARE,null)
 }
 fun clearBlur(target: View) { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) target.setRenderEffect(null) }
}