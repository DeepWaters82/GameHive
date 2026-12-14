package io.github.deepwaters82.gameshive

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView

class SettingsActivity : Screen() {
  private lateinit var list: LinearLayout
  private lateinit var scroll: ScrollView

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setup("Réglages")
    list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    scroll = ScrollView(this).apply { addView(list); clipToPadding = false; isVerticalScrollBarEnabled = false }
    page.addView(scroll, lp(MATCH, 0, 1f))
    fill()
  }

  override fun onInsets(bottom: Int, ime: Int) { scroll.setPadding(0, 0, 0, bottom + dpi(16)) }

  private fun fill() {
    list.removeAllViews()
    section("Affichage")
    if (Build.VERSION.SDK_INT >= 31) toggle("Material You",
      "Couleurs tirées du fond d’écran. Désactivé : thème miel, aux couleurs du logo.", Prefs.materialYou) {
      Prefs.materialYou = it
      list.postDelayed({ recreate() }, 260) // laisse l’interrupteur finir son mouvement
    }
    nav("Icônes", iconLabel()) { iconSheet() }
    nav("Colonnes", if (Prefs.columns == 0) "Automatique (selon la largeur de l’écran)" else "${Prefs.columns} colonnes") { columnSheet() }
    toggle("Nom des jeux", "Afficher le nom sous chaque icône", Prefs.showNames) { Prefs.showNames = it }

    section("Détection")
    toggle("Repérer les jeux par leur moteur",
      "En plus des applis classées « Jeux », reconnaît les jeux faits avec Unity, Unreal, Godot, Cocos, GameMaker… qui ne se déclarent pas comme jeux.",
      Prefs.engineDetect) { Prefs.engineDetect = it; Library.refreshViews() }
    nav("Ajouter ou retirer des jeux", "Choisir à la main ce qui apparaît dans Game Hive") { startActivity(Intent(this, ManageActivity::class.java)) }

    section("À propos")
    val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: ""
    val about = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      background = rounded(p.secondaryContainer, dp(24f))
      setPadding(dpi(20), dpi(20), dpi(20), dpi(20))
    }
    about.addView(text(18f, p.onSecondaryContainer, Type.medium).apply { text = "Game Hive $version" })
    about.addView(text(14f, p.onSecondaryContainer, Type.regular, 0).apply {
      text = "Tous vos jeux au même endroit.\nAucun compte, aucune publicité, aucune connexion Internet : Game Hive n’a même pas l’autorisation d’y accéder. Vos dossiers et réglages restent sur ce téléphone."
      setLineSpacing(0f, 1.15f)
    }, lp(MATCH, WRAP).margins(t = dpi(8)))
    list.addView(about, lp(MATCH, WRAP).margins(dpi(16), dpi(4), dpi(16), dpi(8)))
  }

  private fun section(t: String) {
    list.addView(text(14f, p.primary, Type.medium).apply { text = t; setPadding(dpi(24), dpi(20), dpi(24), dpi(8)) })
  }

  private fun row(title: String, sub: String?): Pair<LinearLayout, LinearLayout> {
    val row = LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL
      minimumHeight = dpi(72)
      setPadding(dpi(24), dpi(12), dpi(24), dpi(12))
      background = ripple(p.onSurface, 0f)
    }
    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    col.addView(text(16f, p.onSurface, Type.regular, 2).apply { text = title })
    if (sub != null) col.addView(text(14f, p.onSurfaceVariant, Type.regular, 0).apply { text = sub; setLineSpacing(0f, 1.1f) }, lp(WRAP, WRAP).margins(t = dpi(2)))
    row.addView(col, lp(0, WRAP, 1f))
    list.addView(row, lp(MATCH, WRAP))
    return row to col
  }

  private fun nav(title: String, sub: String?, click: () -> Unit) {
    row(title, sub).first.setOnClickListener { click() }
  }

  private fun toggle(title: String, sub: String?, value: Boolean, change: (Boolean) -> Unit) {
    val (r, _) = row(title, sub)
    val sw = M3Switch(this, p).apply { set(value, false); isClickable = false; isFocusable = false }
    r.addView(sw, lp(WRAP, WRAP).margins(l = dpi(16)))
    r.setOnClickListener { sw.set(!sw.checked, true); change(sw.checked) }
  }

  private fun iconLabel(): String {
    val s = Prefs.iconStyle
    return when {
      s == "themed" -> "À thème"
      s.startsWith("pack:") -> Icons.packs(this).firstOrNull { it.first == s.substring(5) }?.second?.let { "Pack : $it" } ?: "Pack d’icônes"
      else -> "Celles du système"
    }
  }

  private fun iconSheet() {
    val cur = Prefs.iconStyle
    val s = Sheet(this).title("Icônes")
    s.item(R.drawable.ic_gamepad, "Celles du système",
      "Les icônes que montre votre écran d’accueil, avec la forme et le thème choisis sur le téléphone.", checked = cur == "system") { setIcons("system") }
    if (Build.VERSION.SDK_INT >= 33)
      s.item(R.drawable.ic_gamepad, "À thème",
        "Teintées aux couleurs de Game Hive (fond d’écran ou miel), comme les icônes à thème d’Android. Les jeux sans version monochrome gardent leur icône.",
        checked = cur == "themed") { setIcons("themed") }
    val packs = Icons.packs(this)
    if (packs.isEmpty()) s.item(0, "Aucun pack d’icônes installé", "Installez le même pack que votre lanceur (format ADW / Nova) pour retrouver ses icônes ici.") {}
    else packs.forEach { (pkg, name) ->
      s.item(R.drawable.ic_gamepad, "Pack : $name", checked = cur == "pack:$pkg") { setIcons("pack:$pkg") }
    }
    s.show()
  }

  private fun setIcons(v: String) { Prefs.iconStyle = v; Icons.prepare(this); fill() }

  private fun columnSheet() {
    val s = Sheet(this).title("Colonnes")
    (listOf(0) + (3..7)).forEach { n ->
      s.item(0, if (n == 0) "Automatique" else "$n colonnes", checked = Prefs.columns == n) { Prefs.columns = n; fill() }
    }
    s.show()
  }
}
