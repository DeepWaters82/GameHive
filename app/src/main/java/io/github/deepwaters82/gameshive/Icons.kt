package io.github.deepwaters82.gameshive

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.util.concurrent.Executors

/**
 * Icônes des jeux, au choix :
 * - « system » : l'icône que donne le système aux écrans d'accueil (forme et thème du constructeur,
 *   par exemple les thèmes One UI) ;
 * - « themed » : icône à thème Material You (couche monochrome d'Android 13+, teintée aux couleurs du fond d'écran) ;
 * - « pack:<paquet> » : un pack d'icônes installé (format ADW / Nova, le même que celui du lanceur).
 */
object Icons {
  private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
  }
  private val pool = Executors.newFixedThreadPool(2)
  private val main = Handler(Looper.getMainLooper())
  @Volatile private var style = ""
  @Volatile private var pack: IconPack? = null
  @Volatile private var themeColors = intArrayOf(0, 0)
  /** Change quand les icônes changent de style : les vues rechargent les leurs. */
  @Volatile var version = 0
    private set

  /** À appeler au démarrage et après un changement de réglage ou de thème (clair / sombre). */
  fun prepare(c: Context) {
    val p = Pal(c)
    val colors = intArrayOf(p.primaryContainer, p.onPrimaryContainer)
    val s = Prefs.iconStyle
    if (s != style || !colors.contentEquals(themeColors)) {
      style = s; themeColors = colors; pack = null; cache.evictAll(); version++
    }
  }

  private fun key(a: App, size: Int) = "${a.pkg}|$size"

  fun cached(a: App, size: Int): Bitmap? = cache.get(key(a, size))

  /** Charge l'icône en arrière-plan ; [done] est appelé sur le fil principal. */
  fun load(c: Context, a: App, size: Int, done: (Bitmap) -> Unit) {
    cache.get(key(a, size))?.let { done(it); return }
    val ctx = c.applicationContext
    val s = style
    pool.execute {
      val b = runCatching { render(ctx, a, size, s) }.onFailure { android.util.Log.w("GameHive", "icône ${a.pkg}", it) }.getOrNull() ?: return@execute
      if (s == style) cache.put(key(a, size), b)
      main.post { done(b) }
    }
  }

  private fun render(c: Context, a: App, size: Int, s: String): Bitmap {
    val density = c.resources.displayMetrics.densityDpi
    val base: Drawable = a.info.getIcon(density) ?: c.packageManager.defaultActivityIcon
    val d: Drawable = when {
      s == "themed" -> themed(base) ?: base
      s.startsWith("pack:") -> {
        val p = pack?.takeIf { it.pkg == s.substring(5) } ?: IconPack.load(c, s.substring(5)).also { pack = it }
        return p?.icon(a, base, size) ?: draw(base, size)
      }
      else -> base
    }
    return draw(d, size)
  }

  private fun themed(d: Drawable): Drawable? {
    if (Build.VERSION.SDK_INT < 33 || d !is AdaptiveIconDrawable) return null
    val mono = d.monochrome ?: return null
    val fg = mono.mutate().apply { setTint(themeColors[1]) }
    return AdaptiveIconDrawable(ColorDrawable(themeColors[0]), fg)
  }

  fun draw(d: Drawable, size: Int): Bitmap {
    val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    d.setBounds(0, 0, size, size)
    d.draw(c)
    return b
  }

  /** Packs d'icônes installés : (paquet, nom). */
  fun packs(c: Context): List<Pair<String, String>> {
    val pm = c.packageManager
    val seen = LinkedHashMap<String, String>()
    for (action in listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.anddoes.launcher.THEME")) {
      @Suppress("DEPRECATION")
      for (ri in pm.queryIntentActivities(Intent(action), 0)) {
        val pkg = ri.activityInfo.packageName
        if (pkg !in seen) seen[pkg] = ri.activityInfo.applicationInfo.loadLabel(pm).toString()
      }
    }
    return seen.entries.map { it.key to it.value }.sortedBy { fold(it.second) }
  }
}

/** Pack d'icônes au format ADW / Nova (appfilter.xml). */
class IconPack private constructor(val pkg: String, private val res: Resources) {
  private val byComponent = HashMap<String, String>()
  private val byPackage = HashMap<String, String>()
  private val backs = ArrayList<String>()
  private var mask: String? = null
  private var upon: String? = null
  private var scale = 1f

  private fun drawable(name: String): Drawable? = runCatching {
    val id = res.getIdentifier(name, "drawable", pkg)
    if (id == 0) null else res.getDrawable(id, null)
  }.getOrNull()

  fun icon(a: App, base: Drawable, size: Int): Bitmap {
    val cmp = a.component
    val name = byComponent["${cmp.packageName}/${cmp.className}"] ?: byPackage[cmp.packageName]
    name?.let { n -> drawable(n)?.let { return Icons.draw(it, size) } }
    // Pas d'icône dans le pack : icône d'origine posée sur le fond du pack (comme le ferait le lanceur).
    if (backs.isEmpty() && mask == null && upon == null) return Icons.draw(base, size)
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val back = backs.getOrNull(Math.floorMod(a.pkg.hashCode(), maxOf(1, backs.size)))?.let { drawable(it) }
    back?.let { it.setBounds(0, 0, size, size); it.draw(c) }
    val layer = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val lc = Canvas(layer)
    val inner = (size * scale).toInt()
    val off = (size - inner) / 2
    val src = if (base is AdaptiveIconDrawable) InsetDrawable(base, 0) else base
    src.setBounds(off, off, off + inner, off + inner)
    src.draw(lc)
    mask?.let { drawable(it) }?.let { m ->
      val mb = Icons.draw(m, size)
      lc.drawBitmap(mb, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) })
    }
    c.drawBitmap(layer, null, Rect(0, 0, size, size), Paint(Paint.FILTER_BITMAP_FLAG))
    upon?.let { drawable(it) }?.let { it.setBounds(0, 0, size, size); it.draw(c) }
    return out
  }

  companion object {
    fun load(c: Context, pkg: String): IconPack? = runCatching {
      val res = c.packageManager.getResourcesForApplication(pkg)
      val pack = IconPack(pkg, res)
      val id = res.getIdentifier("appfilter", "xml", pkg)
      val parser: XmlPullParser = if (id != 0) res.getXml(id) else
        XmlPullParserFactory.newInstance().newPullParser().apply { setInput(res.assets.open("appfilter.xml"), "UTF-8") }
      var ev = parser.eventType
      while (ev != XmlPullParser.END_DOCUMENT) {
        if (ev == XmlPullParser.START_TAG) {
          fun attr(n: String): String? = parser.getAttributeValue(null, n)
          when (parser.name) {
            "item" -> {
              val comp = attr("component"); val draw = attr("drawable")
              if (comp != null && draw != null && comp.startsWith("ComponentInfo{")) {
                val inner = comp.removePrefix("ComponentInfo{").removeSuffix("}")
                val p = inner.substringBefore('/')
                var cls = inner.substringAfter('/', "")
                if (cls.startsWith(".")) cls = p + cls
                if (p.isNotEmpty()) {
                  pack.byComponent.putIfAbsent("$p/$cls", draw)
                  pack.byPackage.putIfAbsent(p, draw)
                }
              }
            }
            "iconback" -> for (i in 0 until parser.attributeCount) parser.getAttributeValue(i)?.let { pack.backs += it }
            "iconmask" -> pack.mask = attr("img1")
            "iconupon" -> pack.upon = attr("img1")
            "scale" -> pack.scale = attr("factor")?.toFloatOrNull()?.coerceIn(0.3f, 1.2f) ?: 1f
          }
        }
        ev = parser.next()
      }
      pack
    }.getOrNull()
  }
}
