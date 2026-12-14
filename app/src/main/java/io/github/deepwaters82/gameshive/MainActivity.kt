package io.github.deepwaters82.gameshive

import android.app.Activity
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

class MainActivity : Activity() {
  private lateinit var p: Pal
  private lateinit var root: FrameLayout
  private lateinit var content: LinearLayout
  private lateinit var grid: GridView
  private lateinit var adapter: TileAdapter
  private lateinit var search: EditText
  private lateinit var clear: ImageView
  private lateinit var count: TextView
  private lateinit var empty: LinearLayout
  private lateinit var emptyTitle: TextView
  private lateinit var emptyText: TextView
  private lateinit var fab: LinearLayout
  private lateinit var fabLabel: TextView
  private var panel: FolderPanel? = null
  private var barBottom = 0
  private var imeShown = false
  private val handler = Handler(Looper.getMainLooper())
  private val la by lazy { getSystemService(LauncherApps::class.java) }

  private val onLibrary: () -> Unit = { render() }
  private val reload = Runnable { Library.reload(this) }

  /** Installation, désinstallation, mise à jour : la liste se met à jour d'elle-même. */
  private val packages = object : LauncherApps.Callback() {
    private fun later() { handler.removeCallbacks(reload); handler.postDelayed(reload, 300) }
    override fun onPackageRemoved(packageName: String?, user: UserHandle?) = later()
    override fun onPackageAdded(packageName: String?, user: UserHandle?) = later()
    override fun onPackageChanged(packageName: String?, user: UserHandle?) = later()
    override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = later()
    override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = later()
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    applyHoney()
    super.onCreate(savedInstanceState)
    Library.init(this)
    Icons.prepare(this)
    p = Pal(this)
    edgeToEdge()
    build()
    setContentView(root)
    Library.listen(onLibrary)
    la.registerCallback(packages, handler)
    if (Library.loaded) render()
  }

  override fun onResume() {
    super.onResume()
    if (dynamicColors(this) != p.dynamic) { recreate(); return }
    Icons.prepare(this)
    relayout()
    Library.reload(this)
  }

  override fun onDestroy() {
    Library.unlisten(onLibrary)
    la.unregisterCallback(packages)
    super.onDestroy()
  }

  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    grid.post { relayout() }
    panel?.post { panel?.relayout() }
  }

  // ── Construction de l'écran ──

  @Suppress("DEPRECATION")
  private fun edgeToEdge() {
    if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
    else window.decorView.systemUiVisibility = window.decorView.systemUiVisibility or
      View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
  }

  private fun build() {
    root = FrameLayout(this).apply { setBackgroundColor(p.surface) }
    content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    root.addView(content, frame(MATCH, MATCH))

    // En-tête
    val head = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(dpi(24), dpi(20), dpi(24), dpi(16))
    }
    head.addView(text(34f, p.onSurface, Type.regular).apply { text = getString(R.string.app_name) })
    count = text(14f, p.onSurfaceVariant).apply { text = " " }
    head.addView(count, lp(WRAP, WRAP).margins(t = dpi(6)))
    content.addView(head, lp(MATCH, WRAP))

    // Barre de recherche
    val bar = LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL
      background = rounded(p.containerHigh, dp(28f))
      setPadding(dpi(4), 0, dpi(4), 0)
    }
    bar.addView(iconButton(R.drawable.ic_search, p.onSurfaceVariant, "Rechercher") { focusSearch() })
    search = EditText(this).apply {
      hint = "Rechercher un jeu"
      setHintTextColor(p.onSurfaceVariant)
      setTextColor(p.onSurface)
      textSize = 16f
      background = null
      isSingleLine = true
      setPadding(dpi(4), 0, dpi(4), 0)
      imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
      setOnEditorActionListener { _, id, e ->
        if (id == EditorInfo.IME_ACTION_SEARCH || e?.keyCode == KeyEvent.KEYCODE_ENTER) {
          (adapter.items.firstOrNull() as? Item.Game)?.let { launchGame(it.app, grid.getChildAt(0)) }
          hideKeyboard(); true
        } else false
      }
      addTextChangedListener(object : TextWatcher {
        override fun afterTextChanged(s: Editable?) {
          clear.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
          render(); grid.setSelection(0); updateBack()
        }
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
      })
    }
    bar.addView(search, lp(0, dpi(56), 1f))
    clear = iconButton(R.drawable.ic_close, p.onSurfaceVariant, "Effacer") { search.setText("") }.apply { visibility = View.GONE }
    bar.addView(clear)
    bar.addView(iconButton(R.drawable.ic_sort, p.onSurfaceVariant, "Trier") { sortSheet() })
    bar.addView(iconButton(R.drawable.ic_more, p.onSurfaceVariant, "Plus d’options") { menuSheet() })
    content.addView(bar, lp(MATCH, dpi(56)).margins(dpi(16), 0, dpi(16), dpi(8)))

    // Grille
    val gridBox = FrameLayout(this)
    adapter = TileAdapter(this, p)
    grid = tileGrid().apply {
      adapter = this@MainActivity.adapter
      setPadding(dpi(12), dpi(4), dpi(12), dpi(96))
      setOnItemClickListener { _, v, i, _ -> click(this@MainActivity.adapter.items[i], v) }
      setOnItemLongClickListener { _, v, i, _ -> longClick(this@MainActivity.adapter.items[i], v); true }
      setOnScrollListener(object : AbsListView.OnScrollListener {
        override fun onScrollStateChanged(view: AbsListView?, state: Int) {
          if (state == AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL) hideKeyboard()
        }
        override fun onScroll(view: AbsListView?, first: Int, visible: Int, total: Int) {
          val top = first == 0 && (getChildAt(0)?.top ?: 0) >= paddingTop - dpi(8)
          setFabExtended(top)
        }
      })
      addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ -> if (r - l != or - ol) post { relayout() } }
    }
    gridBox.addView(grid, frame(MATCH, MATCH))
    empty = buildEmpty()
    gridBox.addView(empty, frame(MATCH, MATCH))
    content.addView(gridBox, lp(MATCH, 0, 1f))

    // Bouton flottant « Ajouter »
    fab = LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL
      background = ripple(p.onPrimaryContainer, dp(16f), p.primaryContainer)
      elevation = dp(6f)
      setPadding(dpi(16), 0, dpi(20), 0)
      layoutTransition = android.animation.LayoutTransition().apply { enableTransitionType(android.animation.LayoutTransition.CHANGING); setDuration(250) }
      contentDescription = "Ajouter des jeux"
      setOnClickListener { startActivity(Intent(this@MainActivity, ManageActivity::class.java)) }
    }
    fab.addView(icon(R.drawable.ic_add, p.onPrimaryContainer))
    fabLabel = text(15f, p.onPrimaryContainer, Type.medium).apply { text = "Ajouter" }
    fab.addView(fabLabel, lp(WRAP, WRAP).margins(l = dpi(12)))
    root.addView(fab, frame(WRAP, dpi(56), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dpi(16), dpi(16)) })

    root.setOnApplyWindowInsetsListener { _, ins ->
      val b = bars(ins)
      val ime = imeBottom(ins)
      barBottom = b[3]
      imeShown = ime > 0
      content.setPadding(b[0], b[1], b[2], 0)
      grid.setPadding(grid.paddingLeft, grid.paddingTop, grid.paddingRight, maxOf(b[3], ime) + dpi(96))
      (fab.layoutParams as FrameLayout.LayoutParams).apply { bottomMargin = b[3] + dpi(16); rightMargin = b[2] + dpi(16) }
      fab.requestLayout()
      fab.animate().alpha(if (imeShown) 0f else 1f).translationY(if (imeShown) dp(24f) else 0f).setDuration(200).start()
      fab.isClickable = !imeShown
      ins
    }
  }

  private fun buildEmpty() = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    gravity = Gravity.CENTER
    setPadding(dpi(40), 0, dpi(40), dpi(80))
    visibility = View.GONE
    addView(ImageView(context).apply {
      setImageResource(R.drawable.ic_gamepad)
      imageTintList = android.content.res.ColorStateList.valueOf(p.onSecondaryContainer)
      scaleType = ImageView.ScaleType.FIT_CENTER
      setPadding(dpi(24), dpi(24), dpi(24), dpi(24))
      background = rounded(p.secondaryContainer, dp(36f))
    }, lp(dpi(96), dpi(96)))
    emptyTitle = text(20f, p.onSurface, Type.regular, 2).apply { gravity = Gravity.CENTER }
    addView(emptyTitle, lp(WRAP, WRAP).margins(t = dpi(24)))
    emptyText = text(14f, p.onSurfaceVariant, Type.regular, 0).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.15f) }
    addView(emptyText, lp(WRAP, WRAP).margins(t = dpi(8)))
  }

  private fun setFabExtended(extended: Boolean) {
    if (!::fabLabel.isInitialized) return
    val v = if (extended) View.VISIBLE else View.GONE
    if (fabLabel.visibility != v) {
      fabLabel.visibility = v
      fab.setPadding(dpi(16), 0, if (extended) dpi(20) else dpi(16), 0)
    }
  }

  /** Colonnes et taille des cases selon la largeur (rotation, réglage). */
  fun relayout() {
    val w = grid.width - grid.paddingLeft - grid.paddingRight
    if (w <= 0) return
    val cols = columnsFor(w)
    grid.numColumns = cols
    adapter.metrics = TileMetrics(this, w / cols)
    adapter.notifyDataSetChanged()
  }

  // ── Contenu ──

  private fun render() {
    if (!::adapter.isInitialized) return
    val q = fold(search.text.toString().trim())
    val games = Library.games()
    val items = ArrayList<Item>()
    if (q.isEmpty()) {
      val inFolder = HashSet<String>()
      for (f in Library.sortedFolders()) {
        val g = Library.sorted(Library.gamesIn(f))
        g.forEach { inFolder += it.pkg }
        items += Item.Dir(f, g)
      }
      Library.sorted(games.filter { it.pkg !in inFolder }).forEach { items += Item.Game(it) }
    } else {
      Library.sortedFolders().filter { q in fold(it.name) }.forEach { items += Item.Dir(it, Library.sorted(Library.gamesIn(it))) }
      Library.sorted(games.filter { q in it.sortKey }).forEach { items += Item.Game(it) }
    }
    adapter.items = items
    adapter.notifyDataSetChanged()

    val nf = Library.folders.size
    count.text = if (!Library.loaded) " " else plural(games.size, "jeu", "jeux") + if (nf > 0) " · " + plural(nf, "dossier", "dossiers") else ""
    val showEmpty = Library.loaded && items.isEmpty()
    empty.visibility = if (showEmpty) View.VISIBLE else View.GONE
    if (showEmpty) {
      if (q.isNotEmpty()) {
        emptyTitle.text = "Aucun résultat"
        emptyText.text = "Aucun jeu ne correspond à « ${search.text.toString().trim()} »."
      } else {
        emptyTitle.text = "Aucun jeu pour l’instant"
        emptyText.text = "Game Hive n’a trouvé aucun jeu déclaré comme tel. Touchez « Ajouter » pour choisir vos jeux parmi les applis installées."
      }
    }
    panel?.refresh()
  }

  private fun click(item: Item, v: View) {
    when (item) {
      is Item.Game -> launchGame(item.app, v)
      is Item.Dir -> openFolder(item.folder, v)
    }
  }

  private fun longClick(item: Item, v: View) {
    v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
    when (item) {
      is Item.Game -> gameSheet(item.app)
      is Item.Dir -> folderSheet(item.folder, v)
    }
  }

  fun openFolder(f: Folder, from: View?) {
    hideKeyboard()
    panel?.close()
    panel = FolderPanel(this, f, from).also { root.addView(it, frame(MATCH, MATCH)); it.open() }
    updateBack()
  }

  /** Aperçu du dossier [f] dans la grille principale, s’il est à l’écran (pour l’animation du panneau). */
  fun folderTile(f: Folder): View? {
    if (::grid.isInitialized) for (i in 0 until grid.childCount) {
      val t = grid.getChildAt(i) as? TileView ?: continue
      if ((t.item as? Item.Dir)?.folder?.id == f.id && t.isAttachedToWindow) return t.art
    }
    return null
  }

  fun folderClosed(fp: FolderPanel) {
    root.removeView(fp)
    if (panel === fp) panel = null
    updateBack()
  }

  // ── Feuilles d'actions ──

  fun gameSheet(a: App) {
    val folder = Library.folderOf(a.pkg)
    val origin = when {
      folder != null -> "Dans le dossier « ${folder.name} »"
      Library.isAdded(a.pkg) -> "Ajouté manuellement"
      a.declared -> "Détecté automatiquement"
      a.engine -> "Détecté par son moteur de jeu"
      else -> null
    }
    val s = Sheet(this).header(a.label, origin, Icons.cached(a, dpi(58)) ?: Icons.draw(a.info.getIcon(0), dpi(48)))
    s.item(R.drawable.ic_play, "Jouer") { launchGame(a, null) }
    s.item(R.drawable.ic_folder_move, if (folder == null) "Ranger dans un dossier" else "Changer de dossier") { moveSheet(a) }
    if (folder != null) s.item(R.drawable.ic_out, "Sortir du dossier") { Library.moveTo(listOf(a.pkg), null) }
    s.item(R.drawable.ic_hide, "Retirer de Game Hive", "Le jeu reste installé ; vous pourrez le rajouter avec « Ajouter ».") { Library.setInLibrary(a, false) }
    s.item(R.drawable.ic_info, "Infos sur l’appli") {
      runCatching { la.startAppDetailsActivity(a.component, a.user, null, null) }
    }
    s.item(R.drawable.ic_delete, "Désinstaller", danger = true) {
      runCatching { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}"))) }
    }
    s.show()
  }

  private fun moveSheet(a: App) {
    val current = Library.folderOf(a.pkg)
    val s = Sheet(this).title("Ranger « ${a.label} » dans…")
    for (f in Library.sortedFolders("az")) s.item(R.drawable.ic_folder, f.name, checked = f === current) { Library.moveTo(listOf(a.pkg), f) }
    s.item(R.drawable.ic_folder_add, "Nouveau dossier…") {
      askName("Nouveau dossier", "", "Créer", suggestions()) { name -> Library.createFolder(name, listOf(a.pkg)) }
    }
    s.show()
  }

  fun folderSheet(f: Folder, from: View?) {
    val n = Library.gamesIn(f).size
    Sheet(this).header(f.name, plural(n, "jeu", "jeux"), iconRes = R.drawable.ic_folder)
      .item(R.drawable.ic_folder, "Ouvrir") { openFolder(f, from) }
      .item(R.drawable.ic_add, "Ajouter ou retirer des jeux") { fillFolder(f) }
      .item(R.drawable.ic_edit, "Renommer") { renameFolder(f) }
      .item(R.drawable.ic_delete, "Supprimer le dossier", "Les jeux reviennent dans la grille principale.", danger = true) {
        confirm("Supprimer « ${f.name} » ?", "Le dossier disparaît ; ses jeux restent dans Game Hive, hors dossier.", "Supprimer") { Library.deleteFolder(f) }
      }
      .show()
  }

  fun fillFolder(f: Folder) {
    val all = Library.sorted(Library.games(), "az")
    pickGames("Jeux de « ${f.name} »", all, Library.gamesIn(f).map { it.pkg }.toSet()) { Library.setFolderContent(f, it) }
  }

  fun renameFolder(f: Folder) = askName("Renommer le dossier", f.name, "Renommer") { Library.renameFolder(f, it) }

  private fun suggestions(): List<String> {
    val used = Library.folders.map { fold(it.name) }.toSet()
    return listOf("Émulation", "Gacha", "Action", "Course", "Puzzle", "RPG", "Stratégie", "Multijoueur", "Sport", "Arcade", "Casual")
      .filter { fold(it) !in used }
  }

  private fun newFolder() {
    askName("Nouveau dossier", "", "Créer", suggestions()) { name ->
      val f = Library.createFolder(name, emptyList())
      fillFolder(f)
    }
  }

  private fun sortSheet() {
    val cur = Prefs.sort
    val s = Sheet(this).title("Trier par")
    listOf("az" to "Nom (A → Z)", "za" to "Nom (Z → A)", "recent" to "Joués récemment", "new" to "Installés récemment").forEach { (k, label) ->
      s.item(R.drawable.ic_sort, label, checked = k == cur) { Prefs.sort = k; render() }
    }
    s.show()
  }

  private fun menuSheet() {
    Sheet(this)
      .item(R.drawable.ic_folder_add, "Nouveau dossier") { newFolder() }
      .item(R.drawable.ic_gamepad, "Ajouter ou retirer des jeux") { startActivity(Intent(this, ManageActivity::class.java)) }
      .item(R.drawable.ic_settings, "Réglages") { startActivity(Intent(this, SettingsActivity::class.java)) }
      .show()
  }

  // ── Clavier et retour ──

  private fun focusSearch() {
    search.requestFocus()
    getSystemService(InputMethodManager::class.java).showSoftInput(search, 0)
  }

  private fun hideKeyboard() {
    getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(search.windowToken, 0)
    search.clearFocus()
  }

  private var backCb: Any? = null

  private fun handleBack(): Boolean {
    panel?.let { it.close(); return true }
    if (search.text.isNotEmpty()) { search.setText(""); hideKeyboard(); return true }
    return false
  }

  private fun updateBack() {
    if (Build.VERSION.SDK_INT < 33) return
    val need = panel != null || search.text.isNotEmpty()
    if (need && backCb == null) {
      val cb = OnBackInvokedCallback { handleBack() }
      onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
      backCb = cb
    } else if (!need && backCb != null) {
      onBackInvokedDispatcher.unregisterOnBackInvokedCallback(backCb as OnBackInvokedCallback)
      backCb = null
    }
  }

  @Deprecated("Android 10 à 12")
  @Suppress("DEPRECATION")
  override fun onBackPressed() {
    if (!handleBack()) super.onBackPressed()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    // Retour depuis l'écran d'accueil : on repart d'un écran propre.
    panel?.close()
  }
}

/** Marges des barres système et de l'encoche : gauche, haut, droite, bas. */
@Suppress("DEPRECATION")
fun bars(ins: WindowInsets): IntArray =
  if (Build.VERSION.SDK_INT >= 30) ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).let { intArrayOf(it.left, it.top, it.right, it.bottom) }
  else intArrayOf(ins.systemWindowInsetLeft, ins.systemWindowInsetTop, ins.systemWindowInsetRight, ins.systemWindowInsetBottom)

fun imeBottom(ins: WindowInsets): Int = if (Build.VERSION.SDK_INT >= 30) ins.getInsets(WindowInsets.Type.ime()).bottom else 0
