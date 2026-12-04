package dev.akil.rapidoglyph

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager.LayoutParams
import android.widget.ArrayAdapter
import android.widget.CheckedTextView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

internal class WatchedAppsPicker(private val activity: Activity) {
    private data class App(val id: String, val label: String) {
        override fun toString() = label
    }

    fun show(initial: Set<String>, save: (Set<String>) -> Unit) {
        val pm = activity.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launchable = pm.queryIntentActivities(launcher, 0)
            .associate { it.activityInfo.packageName to it.activityInfo.applicationInfo }
        val sort = Collator.getInstance()
        val apps = (launchable.keys + initial).asSequence()
            .filterNot { it == activity.packageName || it in appVariants }
            .map { id ->
                val info = launchable[id] ?: runCatching { pm.getApplicationInfo(id, 0) }.getOrNull()
                val name = info?.loadLabel(pm)?.toString()?.trim()
                val label = name?.takeUnless { it.isBlank() || it == id } ?: when {
                    info != null -> "Unnamed app"
                    id == "com.rapido.passenger" -> "Rapido (not installed)"
                    else -> "Unavailable app"
                }
                App(id, label)
            }
            .sortedWith { a, b -> sort.compare(a.label, b.label) }
            .toList()
        val searchable = apps.associateWith { normalized(it.label) }
        val selected = initial.toMutableSet()
        val search = EditText(activity).apply {
            hint = "Search apps"
            isSingleLine = true
            minHeight = dp(48)
        }
        val list = ListView(activity)
        val empty = TextView(activity).apply {
            text = "No matching apps"
            gravity = Gravity.CENTER
        }
        val adapter = object : ArrayAdapter<App>(
            activity, android.R.layout.simple_list_item_multiple_choice, android.R.id.text1,
            apps.toMutableList(),
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row = super.getView(position, convertView, parent) as CheckedTextView
                row.isChecked = getItem(position)?.id in selected
                return row
            }
        }
        list.adapter = adapter
        list.setOnItemClickListener { _, row, position, _ ->
            val id = requireNotNull(adapter.getItem(position)).id
            val checked = selected.add(id)
            if (!checked) selected.remove(id)
            (row as CheckedTextView).isChecked = checked
        }
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
            isFocusableInTouchMode = true
            addView(search, LinearLayout.LayoutParams(-1, -2))
            addView(FrameLayout(activity).apply {
                addView(list, FrameLayout.LayoutParams(-1, -1))
                addView(empty, FrameLayout.LayoutParams(-1, -1))
            }, LinearLayout.LayoutParams(-1, dp(340)))
        }
        list.emptyView = empty
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = normalized(s?.toString().orEmpty()).trim()
                adapter.setNotifyOnChange(false)
                adapter.clear()
                adapter.addAll(apps.filter { query in searchable.getValue(it) })
                adapter.notifyDataSetChanged()
                list.setSelection(0)
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        AlertDialog.Builder(activity)
            .setTitle("Watched apps")
            .setView(content)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton("Save apps") { _, _ -> save(selected.toSet()) }
            .create()
            .apply {
                window?.setSoftInputMode(LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                    LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
                show()
                content.requestFocus()
            }
    }

    private val appVariants = setOf(
        "dev.akil.rapidoglyph",
        "dev.akil.rapidoglyph.preview",
        "dev.akil.rapidoglyph.cloudpreview",
        "dev.akil.rapidoglyph.directpreview",
        "dev.akil.rapidoglyph.arrivalpreview",
    )

    private fun normalized(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT)

    private fun dp(dp: Int) = (dp * activity.resources.displayMetrics.density + 0.5f).toInt()
}
