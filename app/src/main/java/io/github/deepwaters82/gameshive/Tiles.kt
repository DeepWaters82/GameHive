package io.github.deepwaters82.gameshive

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** Élément d'une grille : un jeu ou un dossier. */
sealed class Item {
  class Game(val app: App) : Item()
  class Dir(val folder: Folder, val games: List<App>) : Item()
}

/** Dimensions d'une case de grille, déduites de la largeur d'une colonne. */
class TileMetrics(c: Context, colWidth: Int) {
  val names = Prefs.showNames
  val icon = minOf(c.dpi(58), colWidth - c.dpi(18)).coerceAtLeast(c.dpi(36))
  private val labelH = run {
    val paint = Paint().apply { textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12.5f, c.resources.displayMetrics) }
    val fm = paint.fontMetricsInt
    fm.descent - fm.ascent + c.dpi(2)
  }
  val height = c.dpi(10) + icon + (if (names) c.dpi(8) + labelH else 0) + c.dpi(12)
}

/** Nombre de colonnes pour une largeur donnée (réglage, sinon environ 86 dp par case). */
fun Context.columnsFor(widthPx: Int, fixed: Int = Prefs.columns): Int {
  val auto = maxOf(3, (widthPx / resources.displayMetrics.density / 86f).toInt())
  return if (fixed > 0) fixed else auto
}

/** Case de grille : icône (ou aperçu de dossier) et nom. Petit enfoncement quand on appuie. */
class TileView(context: Context, private val p: Pal) : LinearLayout(context) {
  val art = FrameLayout(context)
  var item: Item? = null
    private set
  val img = ImageView(context)
  private val dir = FolderArt(context, p)
  private val label = context.text(12.5f, p.onSurface).apply { gravity = Gravity.CENTER_HORIZONTAL }

  init {
    orientation = VERTICAL
    gravity = Gravity.CENTER_HORIZONTAL
    setPadding(dpi(4), dpi(10), dpi(4), 0)
    background = ripple(p.onSurface, dp(20f))
    art.addView(img, frame(MATCH, MATCH))
    art.addView(dir, frame(MATCH, MATCH))
    addView(art)
    addView(label, lp(MATCH, WRAP).margins(t = dpi(8)))
  }

  fun bind(item: Item, m: TileMetrics) {
    this.item = item
    (art.layoutParams as LayoutParams).apply { width = m.icon; height = m.icon }
    art.requestLayout()
    label.visibility = if (m.names) VISIBLE else GONE
    when (item) {
      is Item.Game -> {
        val a = item.app
        label.text = a.label
        contentDescription = a.label
        dir.visibility = GONE; img.visibility = VISIBLE
        val key = "${Icons.version}|${a.pkg}|${m.icon}"
        if (img.tag != key) {
          img.tag = key
          val cached = Icons.cached(a, m.icon)
          img.setImageBitmap(cached)
          if (cached == null) Icons.load(context, a, m.icon) { b -> if (img.tag == key) { img.setImageBitmap(b); img.postInvalidateOnAnimation() } }
        }
      }
      is Item.Dir -> {
        img.tag = null
        label.text = item.folder.name
        contentDescription = "Dossier ${item.folder.name}, ${plural(item.games.size, "jeu", "jeux")}"
        img.visibility = GONE; dir.visibility = VISIBLE
        dir.set(item.games, m.icon)
      }
    }
  }

  override fun setPressed(pressed: Boolean) {
    if (pressed != isPressed) {
      art.animate().scaleX(if (pressed) 0.88f else 1f).scaleY(if (pressed) 0.88f else 1f)
        .setDuration(if (pressed) 160 else 450).setInterpolator(if (pressed) Motion.standard else Motion.emphasizedDecel).start()
    }
    super.setPressed(pressed)
  }
}

/** Aperçu d'un dossier : carré arrondi avec jusqu'à quatre icônes. */
class FolderArt(context: Context, private val p: Pal) : View(context) {
  private var games: List<App> = emptyList()
  /** Taille des icônes chargées : celle des cases de la grille (déjà en cache), réduites au dessin. */
  private var size = 0
  private val asked = HashSet<String>()
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
  private val r = RectF()
  private val dst = Rect()
  private val folderIcon = context.getDrawable(R.drawable.ic_folder)!!.tinted(p.onSecondaryContainer)

  fun set(list: List<App>, size: Int) {
    games = list.take(4)
    if (size != this.size) asked.clear()
    this.size = size
    invalidate()
  }

  /**
   * Les icônes sont relues dans le cache à chaque dessin : une icône arrivée pendant que la grille
   * recyclait ses cases (invalidation perdue) s’affiche au dessin suivant, et le chargement redessine.
   */
  private fun icon(a: App): Bitmap? {
    Icons.cached(a, size)?.let { return it }
    if (asked.add("${Icons.version}|${a.pkg}")) Icons.load(context, a, size) { postInvalidateOnAnimation() }
    return null
  }

  override fun onDraw(c: Canvas) {
    val w = width.toFloat()
    r.set(0f, 0f, w, height.toFloat())
    paint.color = p.secondaryContainer
    c.drawRoundRect(r, w * 0.3f, w * 0.3f, paint)
    if (games.isEmpty()) {
      val s = (w * 0.42f).toInt(); val o = ((w - s) / 2).toInt()
      folderIcon.setBounds(o, o, o + s, o + s); folderIcon.draw(c)
      return
    }
    val pad = (w * 0.14f).toInt(); val gap = (w * 0.07f).toInt()
    val cell = (width - 2 * pad - gap) / 2
    for (i in 0 until 4) {
      val b = games.getOrNull(i)?.let { icon(it) } ?: continue
      val x = pad + (i % 2) * (cell + gap); val y = pad + (i / 2) * (cell + gap)
      dst.set(x, y, x + cell, y + cell)
      c.drawBitmap(b, null, dst, paint)
    }
  }
}

class TileAdapter(private val c: Context, private val p: Pal) : BaseAdapter() {
  var items: List<Item> = emptyList()
  var metrics = TileMetrics(c, c.dpi(86))

  override fun getCount() = items.size
  override fun getItem(position: Int) = items[position]
  override fun getItemId(position: Int) = position.toLong()
  override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup?): View {
    val v = convertView as? TileView ?: TileView(c, p)
    // Ne pas remplacer les LayoutParams d’une case recyclée : GridView y garde « forceAdd » pour la
    // case qu’il a mesurée d’avance ; sans lui, elle est rattachée sans être attachée à la fenêtre et
    // ses invalidations (icône chargée, ondulation, enfoncement) ne remontent plus.
    val lp = v.layoutParams as? AbsListView.LayoutParams
    if (lp == null) v.layoutParams = AbsListView.LayoutParams(MATCH, metrics.height)
    else if (lp.height != metrics.height) { lp.height = metrics.height; v.requestLayout() }
    v.bind(items[position], metrics)
    return v
  }
}

fun Context.tileGrid(): GridView = GridView(this).apply {
  stretchMode = GridView.STRETCH_COLUMN_WIDTH
  numColumns = 4
  selector = ColorDrawable(0)
  isDrawSelectorOnTop = false
  clipToPadding = false
  verticalSpacing = 0
  horizontalSpacing = 0
  isVerticalScrollBarEnabled = false
  overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
}

/** Lance un jeu avec l'animation d'ouverture partant de sa case. */
fun Activity.launchGame(a: App, from: View?) {
  val la = getSystemService(LauncherApps::class.java)
  try {
    val target = (from as? TileView)?.img?.takeIf { it.visibility == View.VISIBLE } ?: from
    val opts = target?.let { ActivityOptions.makeClipRevealAnimation(it, 0, 0, it.width, it.height).toBundle() }
    val bounds = target?.let { v -> IntArray(2).also { v.getLocationOnScreen(it) }.let { Rect(it[0], it[1], it[0] + v.width, it[1] + v.height) } }
    la.startMainActivity(a.component, a.user, bounds, opts)
    Library.markPlayed(a.pkg)
  } catch (e: Exception) {
    Toast.makeText(this, "Impossible de lancer ${a.label}", Toast.LENGTH_SHORT).show()
  }
}

fun plural(n: Int, one: String, many: String) = "$n ${if (n > 1) many else one}"

fun TextView.bold() = apply { typeface = Type.medium }
