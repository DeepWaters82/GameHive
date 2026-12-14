package io.github.deepwaters82.gameshive

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.graphics.Outline
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Dossier ouvert : carte arrondie posée sur un voile. Elle sort de l’aperçu du dossier (même place,
 * même forme, même couleur) et y retourne en se refermant, par le même mouvement joué à l’envers.
 * Toucher le voile ou « retour » la referme.
 */
@SuppressLint("ViewConstructor")
class FolderPanel(private val act: MainActivity, private val folder: Folder, private val from: View?) : FrameLayout(act) {
  private val p = Pal(act)
  private val scrim = View(act).apply { setBackgroundColor(0x52000000); alpha = 0f }
  private val bg = GradientDrawable().apply { setColor(p.containerHigh) }
  /** Forme visible de la carte, dans ses propres coordonnées (découpe animée). */
  private val shape = RectF()
  private var radius = dp(28f)
  /** Avancement : 0 = carte confondue avec l’aperçu du dossier, 1 = carte ouverte. */
  private var t = 0f
  private val card = LinearLayout(act).apply {
    orientation = LinearLayout.VERTICAL
    background = bg
    outlineProvider = object : ViewOutlineProvider() {
      override fun getOutline(v: View, o: Outline) {
        // Ouverte : toute la carte (sa taille change quand on ajoute ou retire des jeux).
        if (t >= 1f || shape.isEmpty) o.setRoundRect(0, 0, v.width, v.height, radius)
        else o.setRoundRect(shape.left.roundToInt(), shape.top.roundToInt(), shape.right.roundToInt(), shape.bottom.roundToInt(), radius)
      }
    }
    clipToOutline = true
    elevation = dp(6f)
    setPadding(dpi(8), dpi(12), dpi(8), dpi(12))
    isClickable = true
  }
  private val title: TextView = act.text(22f, p.onSurface, Type.regular).apply {
    setPadding(dpi(16), dpi(8), dpi(8), dpi(8))
    background = ripple(p.onSurface, dp(12f))
    setOnClickListener { act.renameFolder(folder) }
  }
  private val sub: TextView = act.text(14f, p.onSurfaceVariant)
  private val hint: TextView = act.text(14f, p.onSurfaceVariant, Type.regular, 0).apply {
    gravity = Gravity.CENTER
    setPadding(dpi(24), dpi(28), dpi(24), dpi(28))
    text = "Ce dossier est vide.\nTouchez + pour y ranger des jeux."
  }
  private val adapter = TileAdapter(act, p)
  private val grid: GridView = act.tileGrid().apply {
    adapter = this@FolderPanel.adapter
    setPadding(0, 0, 0, 0)
    setOnItemClickListener { _, v, i, _ -> (this@FolderPanel.adapter.items[i] as? Item.Game)?.let { act.launchGame(it.app, v) } }
    setOnItemLongClickListener { _, v, i, _ ->
      v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
      (this@FolderPanel.adapter.items[i] as? Item.Game)?.let { act.gameSheet(it.app) }; true
    }
  }
  private var closing = false
  private var anim: ValueAnimator? = null
  private val from0 = RectF()
  private var fromRadius = 0f
  private var fromColor = p.containerHigh

  init {
    addView(scrim, frame(MATCH, MATCH))
    scrim.setOnClickListener { close() }

    val head = LinearLayout(act).apply { gravity = Gravity.CENTER_VERTICAL }
    val names = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    names.addView(title, lp(WRAP, WRAP))
    names.addView(sub, lp(WRAP, WRAP).margins(l = dpi(16)))
    head.addView(names, lp(0, WRAP, 1f))
    head.addView(act.iconButton(R.drawable.ic_add, p.onSurfaceVariant, "Ajouter ou retirer des jeux") { act.fillFolder(folder) })
    head.addView(act.iconButton(R.drawable.ic_more, p.onSurfaceVariant, "Options du dossier") { more() })
    card.addView(head, lp(MATCH, WRAP).margins(b = dpi(8)))
    card.addView(hint, lp(MATCH, WRAP))
    card.addView(grid, lp(MATCH, 0))
    addView(card, frame(0, WRAP, Gravity.CENTER))
    setOnApplyWindowInsetsListener { _, ins -> val b = bars(ins); setPadding(b[0], b[1], b[2], b[3]); ins }
    refresh()
  }

  private fun more() {
    Sheet(act).header(folder.name, sub.text.toString(), iconRes = R.drawable.ic_folder)
      .item(R.drawable.ic_add, "Ajouter ou retirer des jeux") { act.fillFolder(folder) }
      .item(R.drawable.ic_edit, "Renommer") { act.renameFolder(folder) }
      .item(R.drawable.ic_delete, "Supprimer le dossier", "Les jeux reviennent dans la grille principale.", danger = true) {
        act.confirm("Supprimer « ${folder.name} » ?", "Le dossier disparaît ; ses jeux restent dans Game Hive, hors dossier.", "Supprimer") { Library.deleteFolder(folder) }
      }
      .show()
  }

  fun refresh() {
    if (folder !in Library.folders) { close(); return }
    val games = Library.sorted(Library.gamesIn(folder))
    title.text = folder.name
    sub.text = plural(games.size, "jeu", "jeux")
    adapter.items = games.map { Item.Game(it) }
    hint.visibility = if (games.isEmpty()) View.VISIBLE else View.GONE
    grid.visibility = if (games.isEmpty()) View.GONE else View.VISIBLE
    relayout()
  }

  /** Largeur de la carte, colonnes et hauteur de la grille (au plus ~60 % de l'écran). */
  fun relayout() {
    val w = (if (width > 0) width - paddingLeft - paddingRight else act.resources.displayMetrics.widthPixels)
    val h = (if (height > 0) height - paddingTop - paddingBottom else act.resources.displayMetrics.heightPixels)
    val cardW = minOf(w - dpi(32), dpi(600))
    val inner = cardW - card.paddingLeft - card.paddingRight
    val cols = minOf(act.columnsFor(inner, 0), maxOf(3, adapter.items.size))
    grid.numColumns = cols
    adapter.metrics = TileMetrics(act, inner / cols)
    val rows = (adapter.items.size + cols - 1) / cols
    val gridH = minOf(rows * adapter.metrics.height, (h * 0.62f).toInt() - dpi(80)).coerceAtLeast(adapter.metrics.height)
    (card.layoutParams as LayoutParams).width = cardW
    (grid.layoutParams as LinearLayout.LayoutParams).height = gridH
    card.requestLayout()
    adapter.notifyDataSetChanged()
  }

  fun open() {
    card.alpha = 0f
    scrim.alpha = 0f
    post {
      relayout()
      card.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
          card.viewTreeObserver.removeOnPreDrawListener(this)
          if (closing) return true
          origin(act.folderTile(folder) ?: from?.takeIf { it.isAttachedToWindow })
          step(0f)
          run(1f, 450)
          return true
        }
      })
    }
  }

  fun close() {
    if (closing) return
    closing = true
    // L’aperçu a pu bouger (tri, nouveau jeu) : on retourne là où il est maintenant.
    origin(act.folderTile(folder))
    run(0f, 330) { act.folderClosed(this) }
  }

  /** Point de départ (et d’arrivée) : l’aperçu du dossier dans la grille, sinon la carte un peu réduite. */
  private fun origin(tile: View?) {
    if (tile != null && card.width > 0) {
      val a = IntArray(2).also { tile.getLocationInWindow(it) }
      val b = IntArray(2).also { getLocationInWindow(it) }
      val w = tile.width * tile.scaleX; val h = tile.height * tile.scaleY
      from0.set((a[0] - b[0]).toFloat(), (a[1] - b[1]).toFloat(), a[0] - b[0] + w, a[1] - b[1] + h)
      fromRadius = w * 0.3f // comme FolderArt
      fromColor = p.secondaryContainer
    } else {
      val cx = card.left + card.width / 2f; val cy = card.top + card.height / 2f
      val hw = card.width * 0.42f; val hh = card.height * 0.42f
      from0.set(cx - hw, cy - hh, cx + hw, cy + hh)
      fromRadius = dp(28f)
      fromColor = p.containerHigh
    }
  }

  /**
   * Anime l’avancement jusqu’à [to]. Ouverture : départ vif, arrivée douce. Fermeture : accélère
   * puis ralentit juste avant l’aperçu, sans traîner au-dessus de lui ni s’y jeter d’un coup.
   */
  private fun run(to: Float, duration: Long, end: (() -> Unit)? = null) {
    anim?.cancel()
    val start = t
    val opening = to > start
    anim = ValueAnimator.ofFloat(0f, 1f).apply {
      this.duration = duration
      interpolator = LinearInterpolator()
      addUpdateListener {
        val f = it.animatedValue as Float
        val e = (if (opening) Motion.emphasizedDecel else Motion.closing).getInterpolation(f)
        step(start + (to - start) * e)
      }
      if (end != null) addListener(object : AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: Animator) { end() }
      })
      start()
    }
  }

  /** Place la carte à l’avancement [v] : position, taille, coins, couleur, contenu, voile. */
  private fun step(v: Float) {
    t = v
    val w = card.width.toFloat(); val h = card.height.toFloat()
    if (w <= 0f) return
    val ex = card.left + w / 2f; val ey = card.top + h / 2f
    val rw = lerp(from0.width(), w, v); val rh = lerp(from0.height(), h, v)
    card.translationX = lerp(from0.centerX(), ex, v) - ex
    card.translationY = lerp(from0.centerY(), ey, v) - ey
    // Le contenu grandit avec la carte (zoom) ; seul l’autre sens est découpé, autour du centre.
    val s = maxOf(rw / w, rh / h)
    card.scaleX = s; card.scaleY = s
    val lw = rw / s; val lh = rh / s
    shape.set(w / 2f - lw / 2f, h / 2f - lh / 2f, w / 2f + lw / 2f, h / 2f + lh / 2f)
    radius = lerp(fromRadius, dp(28f), v) / s
    card.invalidateOutline()
    bg.setColor(blend(fromColor, p.containerHigh, (v - 0.05f) / 0.45f))
    // Au départ, la carte couvre l’aperçu en fondu ; le contenu n’apparaît qu’une fois la carte assez grande.
    card.alpha = (v / 0.12f).coerceIn(0f, 1f)
    val content = ((v - 0.4f) / 0.45f).coerceIn(0f, 1f)
    for (i in 0 until card.childCount) card.getChildAt(i).alpha = content
    scrim.alpha = v
  }

  private fun lerp(a: Float, b: Float, v: Float) = a + (b - a) * v
}
