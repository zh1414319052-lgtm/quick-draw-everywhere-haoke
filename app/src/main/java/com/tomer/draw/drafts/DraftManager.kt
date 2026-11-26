package com.tomer.draw.drafts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.byox.drawview.enums.CanvasTemplate
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class DraftPageMeta(
    val id: String,
    val title: String,
    val template: CanvasTemplate,
    val bgColor: Int,
    val bgAlpha: Int,
    val updatedAt: Long,
    val bgMatrix: FloatArray? = null
)

data class LoadedDraftPage(
    val meta: DraftPageMeta,
    val bgBitmap: Bitmap?,
    val strokesBitmap: Bitmap?
)

/**
 * Local multi-page auto-saved draft storage under app-private filesDir/drafts.
 * Survives process kills without relying on fragile Java serialization of Android Path objects.
 */
object DraftManager {
    private const val DIR_NAME = "drafts"
    private const val INDEX_FILE = "index.json"
    private const val MAX_PAGES = 20

    private fun rootDir(context: Context): File = File(context.applicationContext.filesDir, DIR_NAME).apply {
        if (!exists()) mkdirs()
    }

    private fun pageDir(context: Context, pageId: String): File = File(rootDir(context), "page_$pageId")

    @Synchronized
    fun listPages(context: Context): List<DraftPageMeta> {
        val indexFile = File(rootDir(context), INDEX_FILE)
        val result = mutableListOf<DraftPageMeta>()
        if (indexFile.isFile) {
            runCatching {
                val array = JSONArray(indexFile.readText())
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val id = obj.optString("id")
                    if (id.isNotBlank()) {
                        result.add(parseMeta(obj))
                    }
                }
            }
        }
        if (result.isEmpty()) {
            val first = DraftPageMeta(
                id = UUID.randomUUID().toString().take(8),
                title = "",
                template = CanvasTemplate.BLANK,
                bgColor = Color.WHITE,
                bgAlpha = 255,
                updatedAt = System.currentTimeMillis()
            )
            result.add(first)
            writeIndex(context, result)
        }
        return result
    }

    @Synchronized
    fun createPage(context: Context, template: CanvasTemplate = CanvasTemplate.BLANK, bgColor: Int = Color.WHITE, bgAlpha: Int = 255): DraftPageMeta {
        val pages = listPages(context).toMutableList()
        if (pages.size >= MAX_PAGES) {
            return pages.last()
        }
        val page = DraftPageMeta(
            id = UUID.randomUUID().toString().take(8),
            title = "",
            template = template,
            bgColor = bgColor,
            bgAlpha = bgAlpha,
            updatedAt = System.currentTimeMillis()
        )
        pages.add(page)
        writeIndex(context, pages)
        return page
    }

    @Synchronized
    fun deletePage(context: Context, pageId: String): List<DraftPageMeta> {
        val pages = listPages(context).filterNot { it.id == pageId }.toMutableList()
        pageDir(context, pageId).deleteRecursively()
        if (pages.isEmpty()) {
            pages.add(DraftPageMeta(
                id = UUID.randomUUID().toString().take(8),
                title = "",
                template = CanvasTemplate.BLANK,
                bgColor = Color.WHITE,
                bgAlpha = 255,
                updatedAt = System.currentTimeMillis()
            ))
        }
        writeIndex(context, pages)
        return pages
    }

    @Synchronized
    fun clearAllDrafts(context: Context) {
        rootDir(context).listFiles()?.forEach { it.deleteRecursively() }
        listPages(context)
    }

    @Synchronized
    fun savePage(
        context: Context,
        pageId: String,
        bgBitmap: Bitmap?,
        bgMatrix: FloatArray?,
        strokesBitmap: Bitmap?,
        template: CanvasTemplate,
        bgColor: Int,
        bgAlpha: Int
    ) {
        val dir = pageDir(context, pageId).apply { if (!exists()) mkdirs() }
        val bgFile = File(dir, "bg.png")
        val strokesFile = File(dir, "strokes.png")

        if (bgBitmap != null && !bgBitmap.isRecycled) {
            writePngAtomic(bgFile, bgBitmap)
        } else if (bgFile.exists()) {
            bgFile.delete()
        }

        if (strokesBitmap != null && !strokesBitmap.isRecycled) {
            writePngAtomic(strokesFile, strokesBitmap)
        } else if (strokesFile.exists()) {
            strokesFile.delete()
        }

        val pages = listPages(context).toMutableList()
        val updatedMeta = DraftPageMeta(
            id = pageId,
            title = pages.firstOrNull { it.id == pageId }?.title ?: "",
            template = template,
            bgColor = bgColor,
            bgAlpha = bgAlpha,
            updatedAt = System.currentTimeMillis(),
            bgMatrix = bgMatrix
        )
        val idx = pages.indexOfFirst { it.id == pageId }
        if (idx >= 0) pages[idx] = updatedMeta else pages.add(updatedMeta)
        writeIndex(context, pages)
    }

    @Synchronized
    fun loadPage(context: Context, pageId: String): LoadedDraftPage? {
        val pages = listPages(context)
        val meta = pages.firstOrNull { it.id == pageId } ?: return null
        val dir = pageDir(context, pageId)
        val bgFile = File(dir, "bg.png")
        val strokesFile = File(dir, "strokes.png")
        val bgBmp = if (bgFile.isFile) runCatching { BitmapFactory.decodeFile(bgFile.absolutePath) }.getOrNull() else null
        val strokesBmp = if (strokesFile.isFile) runCatching { BitmapFactory.decodeFile(strokesFile.absolutePath) }.getOrNull() else null
        return LoadedDraftPage(meta, bgBmp, strokesBmp)
    }

    private fun writePngAtomic(target: File, bitmap: Bitmap) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    private fun writeIndex(context: Context, pages: List<DraftPageMeta>) {
        val array = JSONArray()
        for (p in pages) {
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("title", p.title)
            obj.put("template", p.template.name)
            obj.put("bgColor", p.bgColor)
            obj.put("bgAlpha", p.bgAlpha)
            obj.put("updatedAt", p.updatedAt)
            if (p.bgMatrix != null && p.bgMatrix.size == 9) {
                val m = JSONArray()
                for (v in p.bgMatrix) m.put(v.toDouble())
                obj.put("bgMatrix", m)
            }
            array.put(obj)
        }
        val target = File(rootDir(context), INDEX_FILE)
        val tmp = File(rootDir(context), "$INDEX_FILE.tmp")
        tmp.writeText(array.toString())
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    private fun parseMeta(obj: JSONObject): DraftPageMeta {
        val template = runCatching { CanvasTemplate.valueOf(obj.optString("template", "BLANK")) }
            .getOrDefault(CanvasTemplate.BLANK)
        val matrixArray = obj.optJSONArray("bgMatrix")
        val matrix = if (matrixArray != null && matrixArray.length() == 9) {
            FloatArray(9) { i -> matrixArray.optDouble(i, 0.0).toFloat() }
        } else null
        return DraftPageMeta(
            id = obj.optString("id"),
            title = obj.optString("title", ""),
            template = template,
            bgColor = obj.optInt("bgColor", Color.WHITE),
            bgAlpha = obj.optInt("bgAlpha", 255),
            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
            bgMatrix = matrix
        )
    }
}
