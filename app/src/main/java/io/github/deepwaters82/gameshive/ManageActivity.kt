package io.github.deepwaters82.gameshive

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/** Écran secondaire : barre du haut avec retour et titre, contenu dessous, bord à bord. */
abstract class Screen : Activity() {
  protected lateinit var p: Pal
  protected lateinit var page: LinearLayout

  override fun onCreate(savedInstanceState: android.os.Bundle?) {
    applyHoney()
    super.onCreate(savedInstanceState)
  }

  @Suppress("DEPRECATION")
  protected fun setup(title: String) {
    Library.init(this)
    p = Pal(this)
    if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
    else window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(p.surface) }
    val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dpi(4), dpi(8), dpi(16), dpi(8)) }
    bar.addView(iconButton(R.drawable.ic_back, p.onSurface, "Retour") { finish() })
    bar.addView(text(22f, p.onSurface).apply { text = title }, lp(0, WRAP, 1f).margins(l = dpi(4)))
    page.addView(bar, lp(MATCH, dpi(64)))
    page.setOnApplyWindowInsetsListener { _, ins -> val b = bars(ins); page.setPadding(b[0], b[1], b[2], 0); onInsets(b[3], imeBottom(ins)); ins }
    setContentView(page)
  }

  open fun onInsets(bottom: Int, ime: Int) {}
}

/** Ajout et retrait manuels : toutes les applis lançables, chacune avec son interrupteur. */
class ManageActivity : Screen() {
  private lateinit var list: ListView
  private lateinit var search: EditText
  private lateinit var info: TextView
  private val chips = ArrayList<TextView>()
  private var filter = 0 // 0 = toutes, 1 = dans Game Hive, 2 = autres
  private var shown: List<App> = emptyList()
  /** Après un interrupteur, la liste ne bouge pas (sinon la ligne suivante remonte sous le doigt). */
  private val onLibrary: () -> Unit = { refresh(keepOrder = true) }
  private val iconSize by lazy { dpi(44) }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    Icons.prepare(this)
    setup("Ajouter ou retirer des jeux")

    val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = rounded(p.containerHigh, dp(28f)); setPadding(dpi(4), 0, dpi(4), 0) }
    bar.addView(iconButton(R.drawable.ic_search, p.onSurfaceVariant, "Rechercher") { search.requestFocus(); getSystemService(InputMethodManager::class.java).showSoftInput(search, 0) })
    search = EditText(this).apply {
      hint = "Rechercher une appli"; setHintTextColor(p.onSurfaceVariant); setTextColor(p.onSurface)
      textSize = 16f; background = null; isSingleLine = true
      imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
      addTextChangedListener(object : TextWatcher {
        override fun afterTextChanged(s: Editable?) = refresh()
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
      })
    }
    bar.addView(search, lp(0, dpi(56), 1f))
    page.addView(bar, lp(MATCH, dpi(56)).margins(dpi(16), 0, dpi(16), dpi(12)))

    val row = LinearLayout(this).apply { setPadding(dpi(16), 0, dpi(16), 0) }
    listOf("Toutes", "Dans Game Hive", "Autres applis").forEachIndexed { i, label ->
      val c = chip(p, label, i == filter) { filter = i; chips.forEachIndexed { j, t -> t.styleChip(p, j == i) }; refresh() }
      chips += c
      row.addView(c, lp(WRAP, WRAP).margins(r = dpi(8)))
    }
    page.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }, lp(MATCH, WRAP).margins(b = dpi(4)))

    info = text(13f, p.onSurfaceVariant, Type.regular, 0).apply {
      setPadding(dpi(24), dpi(8), dpi(24), dpi(8))
      setLineSpacing(0f, 1.1f)
    }
    page.addView(info, lp(MATCH, WRAP))

    list = ListView(this).apply {
      adapter = rows
      divider = null
      selector = android.graphics.drawable.ColorDrawable(0)
      clipToPadding = false
      isVerticalScrollBarEnabled = false
      setOnItemClickListener { _, _, i, _ -> val a = shown[i]; Library.setInLibrary(a, !Library.isGame(a)) }
      setOnScrollListener(object : AbsListView.OnScrollListener {
        override fun onScrollStateChanged(v: AbsListView?, s: Int) {
          if (s == AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL) {
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(search.windowToken, 0); search.clearFocus()
          }
        }
        override fun onScroll(v: AbsListView?, a: Int, b: Int, c: Int) {}
      })
    }
    page.addView(list, lp(MATCH, 0, 1f))
    Library.listen(onLibrary)
    if (Library.loaded) refresh() else Library.reload(this)
  }

  override fun onDestroy() { Library.unlisten(onLibrary); super.onDestroy() }

  override fun onInsets(bottom: Int, ime: Int) { list.setPadding(0, 0, 0, maxOf(bottom, ime) + dpi(16)) }

  private fun refresh(keepOrder: Boolean = false) {
    if (keepOrder && shown.isNotEmpty()) {
      // Mêmes lignes, objets à jour (la bibliothèque a pu être relue).
      val byPkg = Library.apps.associateBy { it.pkg }
      shown = shown.mapNotNull { byPkg[it.pkg] }
    } else {
      val q = fold(search.text.toString().trim())
      shown = Library.apps.filter { a ->
        (q.isEmpty() || q in a.sortKey) && when (filter) { 1 -> Library.isGame(a); 2 -> !Library.isGame(a); else -> true }
      }.sortedWith(compareByDescending<App> { Library.isGame(it) }.thenBy { it.sortKey })
    }
    val n = Library.games().size
    info.text = "${plural(n, "jeu", "jeux")} dans Game Hive. Activez une appli pour l’ajouter (émulateur, jeu non reconnu…), désactivez-la pour la retirer."
    rows.notifyDataSetChanged()
  }

  private fun subtitle(a: App): String? = when {
    Library.isAdded(a.pkg) -> "Ajouté manuellement"
    Library.isHidden(a.pkg) -> "Retiré manuellement"
    a.declared -> "Détecté automatiquement"
    Library.auto(a) -> "Détecté par son moteur de jeu"
    else -> null
  }

  private val rows = object : BaseAdapter() {
    override fun getCount() = shown.size
    override fun getItem(i: Int) = shown[i]
    override fun getItemId(i: Int) = i.toLong()
    override fun getView(i: Int, v: View?, parent: ViewGroup?): View {
      val row = v as? LinearLayout ?: LinearLayout(this@ManageActivity).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dpi(72)
        setPadding(dpi(24), dpi(8), dpi(24), dpi(8))
        background = ripple(p.onSurface, 0f)
        layoutParams = AbsListView.LayoutParams(MATCH, WRAP)
        addView(ImageView(context), lp(iconSize, iconSize).margins(r = dpi(16)))
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        col.addView(text(16f, p.onSurface))
        col.addView(text(14f, p.onSurfaceVariant), lp(WRAP, WRAP).margins(t = dpi(2)))
        addView(col, lp(0, WRAP, 1f))
        addView(M3Switch(context, p).apply { isClickable = false; isFocusable = false }, lp(WRAP, WRAP).margins(l = dpi(16)))
      }
      val a = shown[i]
      val img = row.getChildAt(0) as ImageView
      img.tag = a.pkg
      val cached = Icons.cached(a, iconSize)
      img.setImageBitmap(cached)
      if (cached == null) Icons.load(this@ManageActivity, a, iconSize) { b -> if (img.tag == a.pkg) img.setImageBitmap(b) }
      val col = row.getChildAt(1) as LinearLayout
      (col.getChildAt(0) as TextView).text = a.label
      val sub = subtitle(a)
      (col.getChildAt(1) as TextView).apply { text = sub; visibility = if (sub == null) View.GONE else View.VISIBLE }
      val sw = row.getChildAt(2) as M3Switch
      val on = Library.isGame(a)
      // Animer seulement si la même ligne change d'état (pas lors du recyclage).
      sw.set(on, sw.tag == a.pkg && sw.checked != on)
      sw.tag = a.pkg
      return row
    }
  }
}
