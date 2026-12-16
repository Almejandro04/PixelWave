package ec.pixelwave.spike.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import ec.pixelwave.spike.R

/** One palette, taken from the shop at night. Amber is only for actions and active state. */
object Palette {
    const val NIGHT = 0xFF1A1526.toInt()
    const val RAISED = 0xFF2B2440.toInt()
    const val LINE = 0xFF3F3659.toInt()
    const val CREAM = 0xFFF6EBDD.toInt()
    const val LILAC = 0xFFC6BCD9.toInt()
    const val AMBER = 0xFFF2B263.toInt()

    fun faded(color: Int): Int = (color and 0x00FFFFFF) or 0x61000000
}

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

fun Context.bodyFont(): Typeface = resources.getFont(R.font.dm_sans)

private fun Context.boldFont(): Typeface = Typeface.create(bodyFont(), Typeface.BOLD)

fun Context.label(value: String, size: Float, bold: Boolean = false, color: Int = Palette.CREAM): TextView =
    TextView(this).apply {
        text = value
        textSize = size
        typeface = if (bold) context.boldFont() else context.bodyFont()
        setTextColor(color)
    }

fun Context.title(value: String): TextView = label(value, 22f).apply {
    typeface = resources.getFont(R.font.pixelify_sans)
    isAccessibilityHeading = true
}

fun TextView.singleLine(): TextView = apply {
    maxLines = 1
    ellipsize = TextUtils.TruncateAt.END
}

fun Context.row(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}

fun Context.column(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

private fun Context.surface(fill: Int, radiusDp: Int, stroke: Int? = null): Drawable {
    val radius = dp(radiusDp).toFloat()
    val shape = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = radius
        stroke?.let { setStroke(dp(1), it) }
    }
    val mask = GradientDrawable().apply { setColor(Palette.CREAM); cornerRadius = radius }
    return RippleDrawable(ColorStateList.valueOf(0x40F6EBDD), shape, mask)
}

private fun textColors(color: Int) = ColorStateList(
    arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
    intArrayOf(Palette.faded(Palette.LILAC), color)
)

private fun Context.baseButton(text: String, action: () -> Unit): Button = Button(this).apply {
    this.text = text
    textSize = 15f
    typeface = context.boldFont()
    isAllCaps = false
    stateListAnimator = null
    minHeight = dp(52)
    minimumHeight = dp(52)
    minWidth = dp(48)
    minimumWidth = dp(48)
    setPadding(dp(16), dp(8), dp(16), dp(8))
    setOnClickListener { action() }
}

fun Context.primaryButton(text: String, action: () -> Unit): Button = baseButton(text, action).apply {
    setTextColor(textColors(Palette.NIGHT))
    background = surface(Palette.AMBER, 12)
}

fun Context.secondaryButton(text: String, action: () -> Unit): Button = baseButton(text, action).apply {
    setTextColor(textColors(Palette.CREAM))
    background = surface(Palette.RAISED, 12)
}

/** Low-emphasis action, for secondary routes out of a screen. */
fun Context.textButton(text: String, action: () -> Unit): Button = baseButton(text, action).apply {
    setTextColor(textColors(Palette.AMBER))
    background = surface(0, 12)
}

fun Button.styleSegment(selected: Boolean, enabled: Boolean) {
    isEnabled = enabled
    isSelected = selected
    setPadding(context.dp(6), context.dp(8), context.dp(6), context.dp(8))
    setTextColor(textColors(if (selected) Palette.NIGHT else Palette.CREAM))
    background = context.surface(if (selected) Palette.AMBER else Palette.RAISED, 12)
}

fun Context.iconButton(icon: Int, description: String, action: () -> Unit): ImageButton = ImageButton(this).apply {
    setImageResource(icon)
    imageTintList = ColorStateList.valueOf(Palette.CREAM)
    contentDescription = description
    background = surface(0, 24)
    minimumWidth = dp(48)
    minimumHeight = dp(48)
    setOnClickListener { action() }
}

/** The whole row is the target; the switch only shows the state. */
fun Context.switchRow(
    title: String,
    subtitle: TextView,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
): LinearLayout = row().apply {
    minimumHeight = dp(64)
    setPadding(0, dp(8), 0, dp(8))
    background = surface(0, 12)
    val texts = column().apply {
        addView(label(title, 16f, bold = true))
        addView(subtitle)
    }
    addView(texts, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(16) })
    val toggle = Switch(context).apply {
        isChecked = checked
        showText = false
        splitTrack = false
        trackDrawable = context.getDrawable(R.drawable.gesture_toggle_track)
        thumbDrawable = context.getDrawable(R.drawable.gesture_toggle_thumb)
        trackTintList = null
        thumbTintList = null
        switchMinWidth = dp(52)
        minHeight = dp(48)
        contentDescription = title
        setOnCheckedChangeListener { _, value -> onToggle(value) }
    }
    addView(toggle)
    setOnClickListener { toggle.toggle() }
    isFocusable = false
}

enum class Glyph(val rows: List<String>) {
    PREVIOUS(listOf("##.....##", "##...####", "##.######", "#########", "##.######", "##...####", "##.....##")),
    NEXT(listOf("##.....##", "####...##", "######.##", "#########", "######.##", "####...##", "##.....##")),
    PLAY(listOf("##.....", "####...", "######.", "#######", "######.", "####...", "##.....")),
    PAUSE(listOf("##..##", "##..##", "##..##", "##..##", "##..##", "##..##", "##..##"))
}

/** Transport button with a glyph drawn on whole pixels, like the rest of the art. */
class TransportButton(context: Context, glyph: Glyph, private val primary: Boolean) : View(context) {
    var glyph: Glyph = glyph
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    private val paint = Paint()

    init {
        isClickable = true
        isFocusable = true
        background = context.surface(if (primary) Palette.AMBER else Palette.RAISED, if (primary) 20 else 16)
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        alpha = if (enabled) 1f else 0.4f
    }

    override fun getAccessibilityClassName(): CharSequence = Button::class.java.name

    override fun onDraw(canvas: Canvas) {
        val unit = context.dp(if (primary) 4 else 3)
        val left = (width - glyph.rows[0].length * unit) / 2
        val top = (height - glyph.rows.size * unit) / 2
        paint.color = if (primary) Palette.NIGHT else Palette.CREAM
        glyph.rows.forEachIndexed { row, line ->
            line.forEachIndexed { column, cell ->
                if (cell == '#') {
                    val x = left + column * unit
                    val y = top + row * unit
                    canvas.drawRect(x.toFloat(), y.toFloat(), (x + unit).toFloat(), (y + unit).toFloat(), paint)
                }
            }
        }
    }
}
