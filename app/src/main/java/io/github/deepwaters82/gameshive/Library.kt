package io.github.deepwaters82.gameshive

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.zip.ZipFile

/** Une appli lançable du téléphone (jeu ou non). */
class App(
  val pkg: String,
  val label: String,
  val info: LauncherActivityInfo,
  /** L'appli se déclare comme jeu (catégorie « Jeux » ou ancien drapeau isGame). */
  val declared: Boolean,
  val system: Boolean,
  val installed: Long,
  val updated: Long,
) {
  /** Construite avec un moteur de jeu (Unity, Unreal, Godot…), repéré dans l'APK. */
  @Volatile var engine = false
  val component: ComponentName get() = info.componentName
  val user: UserHandle get() = info.user
  val sortKey = fold(label)
}

class Folder(val id: String, var name: String, val apps: MutableList<String>)

/** Réglages de l'appli. */
object Prefs {
  private lateinit var p: SharedPreferences
  fun init(c: Context) { if (!::p.isInitialized) p = c.getSharedPreferences("settings", Context.MODE_PRIVATE) }

  /** "system", "themed" ou "pack:<paquet>". */
  var iconStyle: String
    get() = p.getString("icons", "system")!!
    set(v) = p.edit().putString("icons", v).apply()
  /** 0 = automatique. */
  var columns: Int
    get() = p.getInt("columns", 0)
    set(v) = p.edit().putInt("columns", v).apply()
  var showNames: Boolean
    get() = p.getBoolean("names", true)
    set(v) = p.edit().putBoolean("names", v).apply()
  var engineDetect: Boolean
    get() = p.getBoolean("engine", true)
    set(v) = p.edit().putBoolean("engine", v).apply()
  /** "az", "za", "recent" (joués récemment), "new" (installés récemment). */
  var sort: String
    get() = p.getString("sort", "az")!!
    set(v) = p.edit().putString("sort", v).apply()
  /** Couleurs dynamiques du système (Android 12+) ; sinon thème miel. */
  var materialYou: Boolean
    get() = p.getBoolean("materialYou", true)
    set(v) = p.edit().putBoolean("materialYou", v).apply()
}

object Library {
  private lateinit var prefs: SharedPreferences
  private lateinit var engineCache: SharedPreferences
  private lateinit var played: SharedPreferences
  private val worker = Executors.newSingleThreadExecutor()
  private val main = Handler(Looper.getMainLooper())
  private val listeners = mutableListOf<() -> Unit>()
  @Volatile private var generation = 0

  /** Toutes les applis lançables (sauf Game Hive), triées par nom. */
  var apps: List<App> = emptyList()
    private set
  var loaded = false
    private set
  val folders = mutableListOf<Folder>()
  private val added = mutableSetOf<String>()
  private val hidden = mutableSetOf<String>()

  fun init(c: Context) {
    if (::prefs.isInitialized) return
    val app = c.applicationContext
    Prefs.init(app)
    prefs = app.getSharedPreferences("library", Context.MODE_PRIVATE)
    engineCache = app.getSharedPreferences("engine_cache", Context.MODE_PRIVATE)
    played = app.getSharedPreferences("played", Context.MODE_PRIVATE)
    added += prefs.getStringSet("added", emptySet())!!
    hidden += prefs.getStringSet("hidden", emptySet())!!
    runCatching {
      val arr = JSONArray(prefs.getString("folders", "[]"))
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val list = o.getJSONArray("apps")
        folders += Folder(o.getString("id"), o.getString("name"), MutableList(list.length()) { list.getString(it) })
      }
    }
  }

  fun listen(l: () -> Unit) { listeners += l }
  fun unlisten(l: () -> Unit) { listeners -= l }
  private fun changed() = listeners.toList().forEach { it() }

  /** Relit les applis installées (en arrière-plan), puis cherche les moteurs de jeu non encore connus. */
  fun reload(c: Context) {
    val ctx = c.applicationContext
    val gen = ++generation
    worker.execute {
      val list = scan(ctx)
      main.post {
        if (gen != generation) return@post
        apps = list; loaded = true; changed()
      }
      // Détection par moteur : lente la première fois (lecture des APK), en cache ensuite.
      var found = false
      val edit = engineCache.edit()
      for (a in list) {
        if (gen != generation) return@execute
        val cached = engineCache.getString(a.pkg, null)
        if (cached != null && cached.substringBefore(':') == a.updated.toString()) continue
        val e = if (a.system || a.declared) false else hasEngine(a.info.applicationInfo)
        edit.putString(a.pkg, "${a.updated}:${if (e) 1 else 0}")
        if (e) { a.engine = true; found = true }
      }
      edit.apply()
      if (found) main.post { if (gen == generation) changed() }
    }
  }

  private fun scan(ctx: Context): List<App> {
    val la = ctx.getSystemService(LauncherApps::class.java)
    val me = ctx.packageName
    val pm = ctx.packageManager
    val seen = HashSet<String>()
    val out = ArrayList<App>()
    for (info in la.getActivityList(null, Process.myUserHandle())) {
      val ai = info.applicationInfo
      if (ai.packageName == me || !seen.add(ai.packageName)) continue
      @Suppress("DEPRECATION")
      val declared = ai.category == ApplicationInfo.CATEGORY_GAME || (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0
      val system = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
      val pi = runCatching { pm.getPackageInfo(ai.packageName, 0) }.getOrNull()
      val a = App(
        ai.packageName, info.label?.toString()?.trim().orEmpty().ifEmpty { ai.packageName }, info,
        declared, system, pi?.firstInstallTime ?: 0L, pi?.lastUpdateTime ?: 0L,
      )
      engineCache.getString(a.pkg, null)?.let { if (it.substringBefore(':') == a.updated.toString()) a.engine = it.endsWith(":1") }
      out += a
    }
    out.sortBy { it.sortKey }
    return out
  }

  private val ENGINE_LIBS = setOf(
    "libunity.so", "libil2cpp.so", "libmonobdwgc-2.0.so", // Unity
    "libUE4.so", "libUnreal.so", // Unreal
    "libgodot_android.so", // Godot
    "libcocos2dcpp.so", "libcocos2djs.so", "libcocos2dlua.so", "libcocos.so", // Cocos
    "libyoyo.so", // GameMaker
    "libgdx.so", // libGDX
    "libdmengine.so", // Defold
    "libcorona.so", "libsolar2d.so", // Solar2D
    "librenpython.so", // Ren'Py
  )

  /** Cherche les bibliothèques d'un moteur de jeu dans l'APK (et ses morceaux). */
  private fun hasEngine(ai: ApplicationInfo): Boolean = runCatching {
    ai.nativeLibraryDir?.let { d -> File(d).list()?.let { names -> if (names.any { it in ENGINE_LIBS }) return true } }
    val apks = listOfNotNull(ai.sourceDir) + (ai.splitSourceDirs?.toList() ?: emptyList())
    apks.any { path ->
      ZipFile(path).use { z ->
        val e = z.entries()
        var hit = false
        while (e.hasMoreElements()) {
          val n = e.nextElement().name
          if (n.startsWith("lib/") && n.substringAfterLast('/') in ENGINE_LIBS) { hit = true; break }
        }
        hit
      }
    }
  }.getOrDefault(false)

  // ── Jeux de la bibliothèque ──

  fun auto(a: App) = a.declared || (Prefs.engineDetect && a.engine)
  fun isGame(a: App) = when (a.pkg) { in hidden -> false; in added -> true; else -> auto(a) }
  fun isAdded(pkg: String) = pkg in added
  fun isHidden(pkg: String) = pkg in hidden

  fun games(): List<App> = apps.filter { isGame(it) }
  fun app(pkg: String): App? = apps.firstOrNull { it.pkg == pkg }

  fun setInLibrary(a: App, on: Boolean) {
    if (on) { hidden -= a.pkg; if (!auto(a)) added += a.pkg }
    else { added -= a.pkg; if (auto(a)) hidden += a.pkg; folders.forEach { it.apps -= a.pkg }; saveFolders() }
    prefs.edit().putStringSet("added", HashSet(added)).putStringSet("hidden", HashSet(hidden)).apply()
    changed()
  }

  // ── Dossiers ──

  fun folderOf(pkg: String): Folder? = folders.firstOrNull { pkg in it.apps }

  /** Jeux (installés et dans la bibliothèque) d'un dossier. */
  fun gamesIn(f: Folder): List<App> {
    val set = f.apps.toHashSet()
    return apps.filter { it.pkg in set && isGame(it) }
  }

  fun createFolder(name: String, members: Collection<String>): Folder {
    val f = Folder(System.currentTimeMillis().toString(36), name.trim(), mutableListOf())
    folders += f
    moveTo(members, f)
    return f
  }

  fun renameFolder(f: Folder, name: String) { f.name = name.trim(); saveFolders(); changed() }

  fun deleteFolder(f: Folder) { folders -= f; saveFolders(); changed() }

  /** Range des jeux dans un dossier (ou hors de tout dossier si [f] est nul). */
  fun moveTo(pkgs: Collection<String>, f: Folder?) {
    for (pkg in pkgs) {
      folders.forEach { it.apps -= pkg }
      f?.apps?.add(pkg)
    }
    saveFolders(); changed()
  }

  /** Remplace le contenu d'un dossier (choix multiple « Ajouter des jeux »). */
  fun setFolderContent(f: Folder, pkgs: Collection<String>) {
    val keep = pkgs.toHashSet()
    f.apps.retainAll { it in keep || app(it) == null } // garde les jeux désinstallés pour un retour éventuel
    for (pkg in pkgs) if (pkg !in f.apps) { folders.forEach { if (it !== f) it.apps -= pkg }; f.apps += pkg }
    saveFolders(); changed()
  }

  private fun saveFolders() {
    val arr = JSONArray()
    folders.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("apps", JSONArray(it.apps))) }
    prefs.edit().putString("folders", arr.toString()).apply()
  }

  // ── Tri ──

  fun markPlayed(pkg: String) = played.edit().putLong(pkg, System.currentTimeMillis()).apply()
  fun lastPlayed(pkg: String) = played.getLong(pkg, 0L)

  fun sorted(list: List<App>, mode: String = Prefs.sort): List<App> = when (mode) {
    "za" -> list.sortedByDescending { it.sortKey }
    "recent" -> list.sortedWith(compareByDescending<App> { lastPlayed(it.pkg) }.thenBy { it.sortKey })
    "new" -> list.sortedByDescending { it.installed }
    else -> list.sortedBy { it.sortKey }
  }

  fun sortedFolders(mode: String = Prefs.sort): List<Folder> = when (mode) {
    "za" -> folders.sortedByDescending { fold(it.name) }
    "recent" -> folders.sortedWith(compareByDescending<Folder> { f -> f.apps.maxOfOrNull { lastPlayed(it) } ?: 0L }.thenBy { fold(it.name) })
    else -> folders.sortedBy { fold(it.name) }
  }

  /** Après un changement de réglage qui modifie la liste (détection par moteur). */
  fun refreshViews() = changed()
}
