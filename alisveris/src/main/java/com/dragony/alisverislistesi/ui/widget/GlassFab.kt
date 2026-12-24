package com.dragony.alisverislistesi.ui.widget

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.DrawableRes
import com.dragony.alisverislistesi.R
import com.google.android.material.color.MaterialColors

/** 60dp yuvarlak, cam efektli yüzen "+" butonu. */
class GlassFab @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val density: Float = resources.displayMetrics.density
    private val iconView: ImageView = ImageView(context)

    init {
        val primary: Int = MaterialColors.getColor(
            context,
            com.google.android.material.R.attr.colorPrimary,
            Color.parseColor("#0A84FF")
        )

        val base = GradientDrawable()
        base.shape = GradientDrawable.OVAL
        base.setColor(primary)

        val highlight = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#59FFFFFF"), Color.TRANSPARENT)
        )
        highlight.shape = GradientDrawable.OVAL

        val ring = GradientDrawable()
        ring.shape = GradientDrawable.OVAL
        ring.setColor(Color.TRANSPARENT)
        ring.setStroke(px(1f).coerceAtLeast(1), Color.parseColor("#66FFFFFF"))

        val layers: Array<Drawable> = arrayOf(base, highlight, ring)
        val layer = LayerDrawable(layers)
        // Üst yarıda parlama
        layer.setLayerInset(1, px(7f), px(3f), px(7f), px(26f))
        background = layer

        outlineProvider = ViewOutlineProvider.BACKGROUND
        elevation = 10f * density
        if (Build.VERSION.SDK_INT >= 28) {
            outlineSpotShadowColor = primary
            outlineAmbientShadowColor = primary
        }

        isClickable = true
        isFocusable = true

        iconView.setImageResource(R.drawable.alis_ic_add)
        iconView.imageTintList = ColorStateList.valueOf(Color.WHITE)
        iconView.scaleType = ImageView.ScaleType.FIT_CENTER
        iconView.isClickable = false
        iconView.isFocusable = false
        iconView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        val iconSize: Int = px(26f)
        addView(iconView, FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER))

        pressable(0.9f)
    }

    private fun px(v: Float): Int = (v * density + 0.5f).toInt()

    fun setIcon(@DrawableRes res: Int) {
        iconView.setImageResource(res)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size: Int = px(60f)
        val spec: Int = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)
        super.onMeasure(spec, spec)
    }
}
