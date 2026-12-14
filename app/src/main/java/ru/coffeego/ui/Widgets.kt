package ru.coffeego.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.*
import ru.coffeego.R
import kotlin.math.roundToInt

/** Небольшие общие элементы для экранов с изменяемым количеством карточек */
class Widgets(private val context: Context) {
    fun dp(value: Int) = (value * context.resources.displayMetrics.density).roundToInt()
    fun append(box: LinearLayout, view: View, weight: Boolean = false) {
        val horizontal = box.orientation == LinearLayout.HORIZONTAL
        val params = LinearLayout.LayoutParams(if(horizontal && weight) 0 else if(horizontal) -2 else -1, -2, if(weight) 1f else 0f)
        if(horizontal) params.marginEnd = dp(4) else params.bottomMargin = dp(9)
        box.addView(view,params)
    }
    fun group(parent: LinearLayout, horizontal: Boolean = false, card: Boolean = false): LinearLayout {
        val box = LinearLayout(context)
        box.orientation = if(horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        if(card) {
            box.setBackgroundResource(R.drawable.panel)
            val pad = dp(14)
            box.setPadding(pad,pad,pad,pad)
        }
        append(parent,box,parent.orientation == LinearLayout.HORIZONTAL)
        return box
    }
    fun text(box: LinearLayout, value: String, heading: Boolean = false, bold: Boolean = false): TextView {
        val view = TextView(context)
        view.setTextAppearance(if(heading) R.style.Heading else R.style.Copy)
        view.text = value
        if(bold) { view.setTypeface(Typeface.DEFAULT,Typeface.BOLD); view.setTextColor(context.getColor(R.color.ink)) }
        append(box,view)
        return view
    }
    fun action(box: LinearLayout, label: String, primary: Boolean = false, run: () -> Unit): Button {
        val button = Button(context,null,0,if(primary) R.style.Action else R.style.Quiet)
        button.text = label
        button.minWidth = 0
        button.minimumWidth = 0
        button.setOnClickListener { run() }
        append(box,button,box.orientation==LinearLayout.HORIZONTAL)
        return button
    }
    fun favoriteArt(box: LinearLayout, drink: Int, selected: Boolean, toggle: () -> Unit) {
        val frame = FrameLayout(context)
        val holder = LinearLayout(context)
        holder.orientation = LinearLayout.VERTICAL
        art(holder,drink,94)
        frame.addView(holder)
        val heart = ImageButton(context)
        heart.setImageResource(if(selected) R.drawable.heart_on else R.drawable.heart_off)
        heart.contentDescription = context.getString(if(selected) R.string.unfavorite else R.string.favorite)
        heart.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        heart.setOnClickListener { toggle() }
        frame.addView(heart,FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP or Gravity.END))
        append(box,frame)
    }
    fun art(box: LinearLayout, drink: Int, height: Int) {
        val image = ImageView(context)
        val icons = intArrayOf(R.drawable.cup0,R.drawable.cup1,R.drawable.cup2,R.drawable.cup3)
        image.setImageResource(icons[drink])
        image.setBackgroundResource(R.drawable.art)
        image.scaleType = ImageView.ScaleType.FIT_CENTER
        image.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        box.addView(image,LinearLayout.LayoutParams(-1,dp(height)).apply { bottomMargin=dp(10) })
    }
}
