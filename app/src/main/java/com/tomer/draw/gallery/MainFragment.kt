package com.tomer.draw.gallery

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.preference.PreferenceManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tomer.draw.R
import com.tomer.draw.utils.DRAWING_SAVED
import com.tomer.draw.utils.PREFS_KEYS
import com.tomer.draw.utils.ShareHelper
import com.tomer.draw.utils.UiFeedback
import com.tomer.draw.utils.askDrawOverPermission
import com.tomer.draw.utils.canDrawOverlaysCompat
import com.tomer.draw.windows.HolderService
import java.util.concurrent.Executors

class MainFragment : Fragment() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var worker = Executors.newSingleThreadExecutor()
    private var requestNumber = 0
    private var updatingSwitch = false
    private var openAfterPermission = false
    private var openTransparentAfterPermission = false
    private var pendingImage: Uri? = null

    private var allItems: List<Item> = emptyList()
    private var groupedEntries: List<GalleryEntry> = emptyList()
    private var selectionMode = false
    private val selectedUris = linkedSetOf<Uri>()
    private var adapter: GalleryAdapter? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (view != null) { updateSwitch(); reloadList() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openAfterPermission = savedInstanceState?.getBoolean("openAfterPermission") ?: false
        openTransparentAfterPermission = savedInstanceState?.getBoolean("openTransparentAfterPermission") ?: false
        pendingImage = savedInstanceState?.getString("pendingImage")?.let(Uri::parse)
        ContextCompat.registerReceiver(
            requireContext(), receiver, IntentFilter(DRAWING_SAVED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        inflater.inflate(R.layout.fragment_main, container, false)

    override fun onViewCreated(view: View, state: Bundle?) {
        super.onViewCreated(view, state)
        if (worker.isShutdown) worker = Executors.newSingleThreadExecutor()

        val recycler = view.findViewById<RecyclerView>(R.id.gallery_list)
        val gridManager = GridLayoutManager(requireContext(), 2)
        gridManager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int {
                return if (position in groupedEntries.indices && groupedEntries[position] is GalleryEntry.DateHeader) 2 else 1
            }
        }
        recycler.layoutManager = gridManager

        view.findViewById<Switch>(R.id.enable).setOnCheckedChangeListener { _, enabled ->
            if (!updatingSwitch) {
                if (enabled) enableDrawing(false)
                else HolderService.start(requireContext(), HolderService.ACTION_STOP)
            }
        }
        UiFeedback.bindClick(view.findViewById(R.id.new_drawing), scaleDown = 0.95f) { enableDrawing(true) }
        UiFeedback.bindClick(view.findViewById(R.id.open_transparent), scaleDown = 0.95f) { enableDrawing(true, transparent = true) }
        UiFeedback.bindClick(view.findViewById(R.id.open_image), scaleDown = 0.95f) {
            val intent = Intent(if (Build.VERSION.SDK_INT >= 19) Intent.ACTION_OPEN_DOCUMENT else Intent.ACTION_GET_CONTENT)
                .setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
            try { startActivityForResult(intent, 72) }
            catch (_: ActivityNotFoundException) { toast(R.string.no_image_picker) }
        }
        UiFeedback.bindClick(view.findViewById(R.id.gallery_status), scaleDown = 0.98f) { reloadList() }

        UiFeedback.bindClick(view.findViewById(R.id.multi_select_toggle), scaleDown = 0.93f) {
            if (allItems.isEmpty()) return@bindClick
            setSelectionMode(!selectionMode)
        }
        UiFeedback.bindClick(view.findViewById(R.id.batch_select_all), scaleDown = 0.93f) {
            if (selectedUris.size == allItems.size) {
                selectedUris.clear()
            } else {
                selectedUris.clear()
                selectedUris.addAll(allItems.map { it.uri })
            }
            updateSelectionBar()
            adapter?.notifyDataSetChanged()
        }
        UiFeedback.bindClick(view.findViewById(R.id.batch_share), scaleDown = 0.93f) {
            val uris = allItems.filter { it.uri in selectedUris }.map { it.uri }
            if (uris.isEmpty()) {
                toast(R.string.select_at_least_one)
                return@bindClick
            }
            if (!ShareHelper.shareMultipleImages(requireContext(), uris)) {
                toast(R.string.share_failed)
            }
        }
        UiFeedback.bindClick(view.findViewById(R.id.batch_delete), scaleDown = 0.93f) {
            val targets = allItems.filter { it.uri in selectedUris }
            if (targets.isEmpty()) {
                toast(R.string.select_at_least_one)
                return@bindClick
            }
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.delete)
                .setMessage(getString(R.string.confirm_batch_delete, targets.size))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete) { _, _ ->
                    val appCtx = requireContext().applicationContext
                    worker.execute {
                        targets.forEach { runCatching { DrawingStore.delete(appCtx, it) } }
                        mainHandler.post {
                            if (!isAdded || view == null) return@post
                            setSelectionMode(false)
                            reloadList()
                        }
                    }
                }.show()
        }
    }

    fun openExternalImage(uri: Uri) {
        if (!isAdded) {
            pendingImage = uri
            openAfterPermission = true
            return
        }
        enableDrawing(open = true, image = uri)
    }

    override fun onResume() {
        super.onResume()
        val enabled = PreferenceManager.getDefaultSharedPreferences(requireContext())
            .getBoolean(PREFS_KEYS.ENABLED.key, false)
        if (enabled && requireContext().canDrawOverlaysCompat()) {
            val action = when {
                openTransparentAfterPermission -> HolderService.ACTION_OPEN_TRANSPARENT
                openAfterPermission -> HolderService.ACTION_OPEN
                else -> null
            }
            HolderService.start(requireContext(), action, pendingImage)
            openAfterPermission = false
            openTransparentAfterPermission = false
            pendingImage = null
        }
        updateSwitch()
        reloadList()
    }

    override fun onSaveInstanceState(state: Bundle) {
        state.putBoolean("openAfterPermission", openAfterPermission)
        state.putBoolean("openTransparentAfterPermission", openTransparentAfterPermission)
        state.putString("pendingImage", pendingImage?.toString())
        super.onSaveInstanceState(state)
    }

    @Deprecated("Using Fragment result callback for document picker")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 72 && resultCode == Activity.RESULT_OK) {
            data?.data?.let { uri ->
                if (Build.VERSION.SDK_INT >= 19 && data.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION != 0) {
                    try { requireContext().contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    catch (_: SecurityException) {}
                }
                enableDrawing(true, uri)
            }
        }
    }

    private fun enableDrawing(open: Boolean, image: Uri? = null, transparent: Boolean = false) {
        val context = requireContext()
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean(PREFS_KEYS.ENABLED.key, true).apply()
        if (!context.canDrawOverlaysCompat()) {
            openAfterPermission = open
            openTransparentAfterPermission = transparent
            pendingImage = image
            requireActivity().askDrawOverPermission()
            updateSwitch()
            return
        }
        val action = when {
            transparent -> HolderService.ACTION_OPEN_TRANSPARENT
            open -> HolderService.ACTION_OPEN
            else -> null
        }
        HolderService.start(context, action, image)
        updateSwitch()
    }

    private fun updateSwitch() {
        updatingSwitch = true
        view?.findViewById<Switch>(R.id.enable)?.isChecked = requireContext().canDrawOverlaysCompat() &&
            PreferenceManager.getDefaultSharedPreferences(requireContext()).getBoolean(PREFS_KEYS.ENABLED.key, false)
        updatingSwitch = false
    }

    private fun setSelectionMode(enabled: Boolean) {
        selectionMode = enabled
        if (!enabled) selectedUris.clear()
        updateSelectionBar()
        adapter?.notifyDataSetChanged()
    }

    private fun updateSelectionBar() {
        val root = view ?: return
        root.findViewById<View>(R.id.multi_select_bar).visibility = if (selectionMode) View.VISIBLE else View.GONE
        root.findViewById<TextView>(R.id.multi_select_toggle).setText(if (selectionMode) R.string.done else R.string.multi_select)
        root.findViewById<TextView>(R.id.selected_count).text = getString(R.string.selected_count_format, selectedUris.size)
    }

    private fun reloadList() {
        val root = view ?: return
        val context = requireContext().applicationContext
        val request = ++requestNumber
        val status = root.findViewById<TextView>(R.id.gallery_status)
        status.setText(R.string.loading_drawings)
        status.visibility = View.VISIBLE
        worker.execute {
            val result = runCatching { DrawingStore.list(context) }
            mainHandler.post {
                if (view !== root || request != requestNumber || !isAdded) return@post
                result.onSuccess { items ->
                    allItems = items
                    selectedUris.retainAll(items.map { it.uri }.toSet())
                    if (items.isEmpty()) setSelectionMode(false)
                    root.findViewById<TextView>(R.id.gallery_count_badge)?.apply {
                        text = items.size.toString()
                        visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
                    }
                    status.setText(R.string.no_drawings)
                    status.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
                    groupedEntries = GalleryAdapter.groupByDate(
                        items,
                        getString(R.string.date_today),
                        getString(R.string.date_yesterday)
                    )
                    val newAdapter = GalleryAdapter(
                        entries = groupedEntries,
                        isSelectionMode = { selectionMode },
                        isSelected = { it.uri in selectedUris },
                        onClick = { item ->
                            if (selectionMode) toggleSelectItem(item) else viewImage(item)
                        },
                        onLongClick = { item ->
                            if (selectionMode) toggleSelectItem(item) else imageOptions(item)
                        }
                    )
                    adapter = newAdapter
                    root.findViewById<RecyclerView>(R.id.gallery_list).adapter = newAdapter
                    updateSelectionBar()
                }.onFailure {
                    status.setText(R.string.load_failed)
                    status.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun toggleSelectItem(item: Item) {
        if (!selectedUris.add(item.uri)) selectedUris.remove(item.uri)
        updateSelectionBar()
        adapter?.notifyDataSetChanged()
    }

    private fun viewImage(item: Item) {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(item.uri, item.mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri(item.name, item.uri)
        try { startActivity(intent) }
        catch (_: ActivityNotFoundException) { toast(R.string.no_image_viewer) }
    }

    private fun imageOptions(item: Item) {
        val actions = arrayOf(
            getString(R.string.edit),
            getString(R.string.share),
            getString(R.string.copy_to_clipboard),
            getString(R.string.rename),
            getString(R.string.multi_select),
            getString(R.string.delete)
        )
        AlertDialog.Builder(requireContext())
            .setTitle(item.name)
            .setItems(actions) { _, selected ->
                when (selected) {
                    0 -> enableDrawing(true, item.uri)
                    1 -> if (!ShareHelper.shareImage(requireContext(), item.uri, item.mimeType)) toast(R.string.share_failed)
                    2 -> toast(
                        if (ShareHelper.copyImageUriToClipboard(requireContext(), item.uri)) R.string.copied_to_clipboard
                        else R.string.copy_failed
                    )
                    3 -> promptRename(item)
                    4 -> {
                        selectionMode = true
                        selectedUris.clear()
                        selectedUris.add(item.uri)
                        updateSelectionBar()
                        adapter?.notifyDataSetChanged()
                    }
                    5 -> confirmDeleteSingle(item)
                }
            }.show()
    }

    private fun promptRename(item: Item) {
        val input = EditText(requireContext()).apply {
            setSingleLine(true)
            setText(item.name.substringBeforeLast('.'))
            setSelection(text.length)
        }
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.rename)
            .setView(input)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isEmpty()) return@setPositiveButton
                val appCtx = requireContext().applicationContext
                worker.execute {
                    val ok = runCatching { DrawingStore.rename(appCtx, item, newName) }.getOrDefault(false)
                    mainHandler.post {
                        if (!isAdded || view == null) return@post
                        if (ok) {
                            toast(R.string.rename_success)
                            reloadList()
                        } else {
                            toast(R.string.rename_failed)
                        }
                    }
                }
            }.show()
    }

    private fun confirmDeleteSingle(item: Item) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.delete)
            .setMessage(getString(R.string.confirm_delete, item.name))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                val context = requireContext().applicationContext
                worker.execute {
                    val deleted = runCatching { DrawingStore.delete(context, item) }.getOrDefault(false)
                    mainHandler.post {
                        if (!isAdded || view == null) return@post
                        if (deleted) reloadList() else toast(R.string.delete_failed)
                    }
                }
            }.show()
    }

    private fun toast(message: Int) = Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()

    override fun onDestroyView() {
        requestNumber++
        view?.findViewById<RecyclerView>(R.id.gallery_list)?.adapter = null
        worker.shutdownNow()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroyView()
    }

    override fun onDestroy() {
        requireContext().unregisterReceiver(receiver)
        super.onDestroy()
    }
}
