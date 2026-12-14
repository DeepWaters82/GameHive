package io.github.deepwaters82.gameshive

import android.app.Activity
import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView

/** Feuille modale Material 3 qui monte du bas de l'écran. */
class Sheet(private val act: Activity) {
  private val p = Pal(act)
  private val dialog = Dialog(act, R.style.Theme_Hive_Sheet)
  private val body = LinearLayout(act).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(0, 0, 0, act.dpi(20))
  }

  init {
    body.addView(View(act).apply { background = rounded(withAlpha(p.onSurfaceVariant, 0.4f), dp(2f)) },
      lp(act.dpi(32), act.dpi(4)).apply { gravity = Gravity.CENTER_HORIZONTAL; setMargins(0, act.dpi(16), 0, act.dpi(12)) })
  }

  fun header(title: String, subtitle: String? = null, icon: Bitmap? = null, iconRes: Int = 0): Sheet {
    val row = LinearLayout(act).apply {
      gravity = Gravity.CENTER_VERTICAL
      setPadding(act.dpi(24), act.dpi(4), act.dpi(24), act.dpi(12))
    }
    if (icon != null) row.addView(ImageView(act).apply { setImageBitmap(icon) }, lp(act.dpi(48), act.dpi(48)).margins(r = act.dpi(16)))
    else if (iconRes != 0) row.addView(ImageView(act).apply {
      setImageResource(iconRes); imageTintList = android.content.res.ColorStateList.valueOf(p.onSecondaryContainer)
      scaleType = ImageView.ScaleType.CENTER; background = rounded(p.secondaryContainer, act.dp(16f))
    }, lp(act.dpi(48), act.dpi(48)).margins(r = act.dpi(16)))
    val col = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    col.addView(act.text(20f, p.onSurface, Type.regular, 2).apply { text = title })
    if (subtitle != null) col.addView(act.text(14f, p.onSurfaceVariant, Type.regular, 2).apply { text = subtitle }, lp(WRAP, WRAP).margins(t = act.dpi(4)))
    row.addView(col, lp(0, WRAP, 1f))
    body.addView(row)
    body.addView(View(act).apply { setBackgroundColor(p.outlineVariant) }, lp(MATCH, 1).margins(act.dpi(24), 0, act.dpi(24), act.dpi(8)))
    return this
  }

  fun title(t: String): Sheet {
    body.addView(act.text(14f, p.onSurfaceVariant, Type.medium).apply { text = t; setPadding(act.dpi(24), act.dpi(4), act.dpi(24), act.dpi(8)) })
    return this
  }

  /** Ligne d'action. [checked] non nul : choix exclusif (coche à droite si vrai). */
  fun item(iconRes: Int, label: String, subtitle: String? = null, checked: Boolean? = null, danger: Boolean = false, keepOpen: Boolean = false, click: () -> Unit): Sheet {
    val fg = if (danger) p.error else p.onSurface
    val row = LinearLayout(act).apply {
      gravity = Gravity.CENTER_VERTICAL
      minimumHeight = act.dpi(56)
      setPadding(act.dpi(24), act.dpi(8), act.dpi(24), act.dpi(8))
      background = ripple(p.onSurface, 0f)
      setOnClickListener { if (!keepOpen) dialog.dismiss(); click() }
    }
    if (iconRes != 0) row.addView(act.icon(iconRes, if (danger) fg else if (checked == true) p.primary else p.onSurfaceVariant), lp(act.dpi(24), act.dpi(24)).margins(r = act.dpi(16)))
    val col = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    col.addView(act.text(16f, fg, if (checked == true) Type.medium else Type.regular, 2).apply { text = label })
    if (subtitle != null) col.addView(act.text(14f, p.onSurfaceVariant, Type.regular, 3).apply { text = subtitle }, lp(WRAP, WRAP).margins(t = act.dpi(2)))
    row.addView(col, lp(0, WRAP, 1f))
    if (checked == true) row.addView(act.icon(R.drawable.ic_check, p.primary), lp(act.dpi(24), act.dpi(24)).margins(l = act.dpi(12)))
    body.addView(row, lp(MATCH, WRAP))
    return this
  }

  fun show() {
    val scroll = ScrollView(act).apply {
      addView(body)
      background = roundedTop(p.container, act.dp(28f))
      clipToOutline = true
      isVerticalScrollBarEnabled = false
    }
    dialog.setContentView(scroll)
    dialog.setCanceledOnTouchOutside(true)
    val dm = act.resources.displayMetrics
    dialog.window?.apply {
      setLayout(minOf(dm.widthPixels, act.dpi(640)), ViewGroup.LayoutParams.WRAP_CONTENT)
      setGravity(Gravity.BOTTOM)
      // La feuille descend sous la barre de navigation (fond continu jusqu’en bas de l’écran).
      if (android.os.Build.VERSION.SDK_INT >= 30) {
        attributes = attributes.apply { fitInsetsTypes = 0 }
        setDecorFitsSystemWindows(false)
        scroll.setOnApplyWindowInsetsListener { _, ins ->
          body.setPadding(0, 0, 0, act.dpi(20) + bars(ins)[3]); ins
        }
      } else legacyNavBar(this, p.container)
    }
    dialog.show()
  }
}

@Suppress("DEPRECATION")
private fun legacyNavBar(w: android.view.Window, color: Int) {
  w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
  w.navigationBarColor = color
}

/** Carte de boîte de dialogue Material 3 (coins de 28 dp). */
private class Card(val act: Activity, title: String) {
  val p = Pal(act)
  val dialog = Dialog(act, R.style.Theme_Hive_Dialog)
  val body = LinearLayout(act).apply {
    orientation = LinearLayout.VERTICAL
    background = rounded(p.containerHigh, act.dp(28f))
    setPadding(act.dpi(24), act.dpi(24), act.dpi(24), act.dpi(16))
  }
  val buttons = LinearLayout(act).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }

  init {
    body.addView(act.text(24f, p.onSurface, Type.regular, 3).apply { text = title }, lp(MATCH, WRAP).margins(b = act.dpi(16)))
  }

  fun button(label: String, kind: Int = BTN_TEXT, click: () -> Unit) {
    buttons.addView(act.button(label, kind, p) { click() }, lp(WRAP, WRAP).margins(l = act.dpi(8)))
  }

  fun show(): Dialog {
    body.addView(buttons, lp(MATCH, WRAP).margins(t = act.dpi(20)))
    dialog.setContentView(body)
    val dm = act.resources.displayMetrics
    dialog.window?.setLayout(minOf(dm.widthPixels - act.dpi(48), act.dpi(560)), ViewGroup.LayoutParams.WRAP_CONTENT)
    dialog.show()
    return dialog
  }
}

/** Champ de saisie Material 3 « outlined » (bord plus épais et coloré quand il a le focus). */
fun Activity.outlinedField(p: Pal, hint: String): EditText = EditText(this).apply {
  this.hint = hint
  setHintTextColor(p.onSurfaceVariant)
  setTextColor(p.onSurface)
  textSize = 16f
  isSingleLine = true
  setPadding(dpi(16), dpi(14), dpi(16), dpi(14))
  background = StateListDrawable().apply {
    addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().apply { cornerRadius = dp(12f); setStroke(dpi(2), p.primary) })
    addState(intArrayOf(), GradientDrawable().apply { cornerRadius = dp(12f); setStroke(dpi(1), p.outline) })
  }
}

/** Puce Material 3 (suggestion ou filtre). */
fun Activity.chip(p: Pal, label: String, selected: Boolean = false, click: (TextView) -> Unit): TextView = text(14f, if (selected) p.onSecondaryContainer else p.onSurfaceVariant, Type.medium).apply {
  text = label
  gravity = Gravity.CENTER
  minHeight = dpi(32)
  setPadding(dpi(16), 0, dpi(16), 0)
  styleChip(p, selected)
  setOnClickListener { click(this) }
}

fun TextView.styleChip(p: Pal, selected: Boolean) {
  setTextColor(if (selected) p.onSecondaryContainer else p.onSurfaceVariant)
  val shape = GradientDrawable().apply {
    cornerRadius = dp(8f)
    if (selected) setColor(p.secondaryContainer) else setStroke(dpi(1), p.outlineVariant)
  }
  background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(withAlpha(p.onSurface, 0.12f)), shape, null)
  if (selected) {
    val d = context.getDrawable(R.drawable.ic_check)!!.tinted(p.onSecondaryContainer)
    d.setBounds(0, 0, dpi(18), dpi(18))
    setCompoundDrawablesRelative(d, null, null, null)
    compoundDrawablePadding = dpi(8)
    setPaddingRelative(dpi(8), 0, dpi(16), 0)
  } else {
    setCompoundDrawablesRelative(null, null, null, null)
    setPaddingRelative(dpi(16), 0, dpi(16), 0)
  }
}

/** Demande un nom (dossier), avec des suggestions en puces. */
fun Activity.askName(title: String, initial: String, okLabel: String, suggestions: List<String> = emptyList(), ok: (String) -> Unit) {
  val card = Card(this, title)
  val p = card.p
  val field = outlinedField(p, "Nom du dossier").apply {
    setText(initial); setSelection(initial.length)
    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    imeOptions = EditorInfo.IME_ACTION_DONE
  }
  card.body.addView(field, lp(MATCH, WRAP))
  if (suggestions.isNotEmpty()) {
    val row = LinearLayout(this)
    suggestions.forEach { s -> row.addView(chip(p, s) { field.setText(s); field.setSelection(s.length) }, lp(WRAP, WRAP).margins(r = dpi(8))) }
    card.body.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }, lp(MATCH, WRAP).margins(t = dpi(16)))
  }
  var dialog: Dialog? = null
  fun submit() {
    val name = field.text.toString().trim()
    if (name.isEmpty()) { field.error = "Donnez un nom"; return }
    dialog?.dismiss(); ok(name)
  }
  field.setOnEditorActionListener { _, id, e -> if (id == EditorInfo.IME_ACTION_DONE || e?.keyCode == KeyEvent.KEYCODE_ENTER) { submit(); true } else false }
  card.button("Annuler") { dialog?.dismiss() }
  card.button(okLabel) { submit() }
  dialog = card.show()
  dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
  field.requestFocus()
}

fun Activity.confirm(title: String, message: String, okLabel: String, ok: () -> Unit) {
  val card = Card(this, title)
  card.body.addView(text(14f, card.p.onSurfaceVariant, Type.regular, 0).apply { text = message; setLineSpacing(0f, 1.15f) })
  var d: Dialog? = null
  card.button("Annuler") { d?.dismiss() }
  card.button(okLabel) { d?.dismiss(); ok() }
  d = card.show()
}

/** Choix multiple de jeux (pour remplir un dossier). */
fun Activity.pickGames(title: String, candidates: List<App>, selected: Set<String>, ok: (Set<String>) -> Unit) {
  val card = Card(this, title)
  val p = card.p
  val chosen = selected.toMutableSet()
  var shown = candidates
  val size = dpi(40)

  val adapter = object : BaseAdapter() {
    override fun getCount() = shown.size
    override fun getItem(i: Int) = shown[i]
    override fun getItemId(i: Int) = i.toLong()
    override fun getView(i: Int, v: View?, parent: ViewGroup?): View {
      val row = v as? LinearLayout ?: LinearLayout(this@pickGames).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dpi(4), 0, dpi(4), 0)
        layoutParams = AbsListView.LayoutParams(MATCH, dpi(56))
        background = ripple(p.onSurface, dp(12f))
        addView(ImageView(context), lp(size, size).margins(r = dpi(16)))
        addView(text(16f, p.onSurface), lp(0, WRAP, 1f))
        addView(ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER }, lp(dpi(24), dpi(24)).margins(l = dpi(12)))
      }
      val a = shown[i]
      val img = row.getChildAt(0) as ImageView
      img.tag = a.pkg
      img.setImageBitmap(Icons.cached(a, size))
      if (Icons.cached(a, size) == null) Icons.load(this@pickGames, a, size) { b -> if (img.tag == a.pkg) img.setImageBitmap(b) }
      (row.getChildAt(1) as TextView).text = a.label
      val check = row.getChildAt(2) as ImageView
      if (a.pkg in chosen) {
        check.setImageResource(R.drawable.ic_check)
        check.imageTintList = android.content.res.ColorStateList.valueOf(p.onPrimary)
        check.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(p.primary) }
      } else {
        check.setImageDrawable(null)
        check.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setStroke(dpi(2), p.outline) }
      }
      return row
    }
  }

  if (candidates.size > 8) {
    val search = outlinedField(p, "Rechercher").apply { imeOptions = EditorInfo.IME_ACTION_SEARCH }
    search.addTextChangedListener(object : TextWatcher {
      override fun afterTextChanged(s: Editable?) {
        val q = fold(s.toString().trim())
        shown = if (q.isEmpty()) candidates else candidates.filter { q in it.sortKey }
        adapter.notifyDataSetChanged()
      }
      override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
      override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
    })
    card.body.addView(search, lp(MATCH, WRAP).margins(b = dpi(8)))
  }
  if (candidates.isEmpty()) {
    card.body.addView(text(14f, p.onSurfaceVariant, Type.regular, 0).apply { text = "Aucun jeu dans Game Hive pour l’instant." })
  } else {
    val list = ListView(this).apply {
      this.adapter = adapter
      divider = null
      selector = android.graphics.drawable.ColorDrawable(0)
      isVerticalScrollBarEnabled = false
      setOnItemClickListener { _, _, i, _ ->
        val pkg = shown[i].pkg
        if (!chosen.add(pkg)) chosen -= pkg
        adapter.notifyDataSetChanged()
      }
    }
    val h = minOf(candidates.size * dpi(56), (resources.displayMetrics.heightPixels * 0.5f).toInt())
    card.body.addView(FrameLayout(this).apply { addView(list, frame(MATCH, MATCH)) }, lp(MATCH, h))
  }
  var d: Dialog? = null
  card.button("Annuler") { d?.dismiss() }
  card.button("OK") { d?.dismiss(); ok(chosen) }
  d = card.show()
}
