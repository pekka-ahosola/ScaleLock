package com.ahosola.scalelock

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ahosola.scalelock.databinding.ActivityPickerBinding
import com.ahosola.scalelock.databinding.ItemAppBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AppItem(val pkg: String, val label: String, val icon: Drawable)

/** Every app with a launcher icon, except the ones in [except]. */
suspend fun launchableApps(context: Context, except: Set<String>): List<AppItem> =
    withContext(Dispatchers.IO) {
        val pm = context.packageManager
        pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        )
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName !in except }
            .map {
                val app = it.activityInfo.applicationInfo
                AppItem(app.packageName, pm.getApplicationLabel(app).toString(), pm.getApplicationIcon(app))
            }
            .sortedBy { it.label.lowercase() }
    }

/** Picks either the apps to block, or (with [EXTRA_SCALE]) the one app that syncs the scale. */
class AppPickerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPickerBinding
    private lateinit var prefs: Prefs
    private val adapter = Adapter()
    private var all: List<AppItem> = emptyList()
    private val pickScale by lazy { intent.getBooleanExtra(EXTRA_SCALE, false) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPickerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.padForSystemBars()
        prefs = Prefs(this)

        binding.tvTitle.setText(if (pickScale) R.string.scale_picker_title else R.string.picker_title)
        binding.tvHint.setText(if (pickScale) R.string.scale_picker_hint else R.string.picker_hint)
        binding.btnDone.setOnClickListener { finish() }
        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = adapter
        binding.etSearch.doAfterTextChanged { show() }

        lifecycleScope.launch {
            val except = if (pickScale) setOf(packageName) else ProtectedApps.find(this@AppPickerActivity)
            val chosen = selected()
            all = launchableApps(this@AppPickerActivity, except)
                .sortedByDescending { it.pkg in chosen }
            binding.progress.isVisible = false
            show()
        }
    }

    private fun selected(): Set<String> =
        if (pickScale) setOfNotNull(prefs.scaleApp) else prefs.blockedApps

    private fun show() {
        val q = binding.etSearch.text?.toString()?.trim().orEmpty()
        adapter.items = all.filter { it.label.contains(q, ignoreCase = true) }
        adapter.notifyDataSetChanged()
    }

    private fun toggle(item: AppItem) {
        if (pickScale) {
            prefs.scaleApp = item.pkg
            prefs.blockedApps -= item.pkg
            finish()
        } else if (item.pkg in prefs.blockedApps) {
            prefs.blockedApps -= item.pkg
        } else {
            prefs.blockedApps += item.pkg
        }
    }

    private inner class Adapter : RecyclerView.Adapter<Holder>() {
        var items: List<AppItem> = emptyList()

        override fun getItemCount() = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemAppBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.binding.icon.setImageDrawable(item.icon)
            holder.binding.check.text = item.label
            holder.binding.check.isChecked = item.pkg in selected()
            holder.binding.check.setOnClickListener { toggle(item) }
        }
    }

    private class Holder(val binding: ItemAppBinding) : RecyclerView.ViewHolder(binding.root)

    companion object {
        const val EXTRA_SCALE = "scale"
    }
}
