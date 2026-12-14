package com.fotolapor.poc.report

import android.content.Context
import android.util.AtomicFile
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.StampLogo
import java.io.File
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

internal data class WatermarkPreset(
    val id: String,
    val name: String,
    val config: ReportPhotoWatermarkConfigV1,
    val isDefault: Boolean = false,
)

/**
 * A local catalog of cosmetic choices only, unrelated to custom report-template quotas.
 * Never store permission, GPS, current customer, profile metadata or a live picker URI.
 * Captures have their own signed snapshot. Mutating or removing a preset cannot affect them.
 * Perform all operations on Dispatchers.IO.
 */
internal class WatermarkPresetStore(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "watermark-presets-v1.json"))

    fun list(): List<WatermarkPreset> = synchronized(lock) {
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) return@synchronized emptyList()
        val blob = file.readFully()
        require(blob.size <= MAX_BYTES)
        val data = JSONObject(String(blob, Charsets.UTF_8))
        require(data.getInt("version") == 1)
        val defaultId = if (data.isNull("defaultId")) null else data.getString("defaultId")
        val presets = data.getJSONArray("presets")
        val result = List(presets.length()) { index ->
            val item = presets.getJSONObject(index)
            val key = item.getString("id")
            require(key.isNotBlank())
            val config = ReportPhotoWatermarkConfigJson.decode(item.getString("config"))
            require(config.style.evidenceCode == null) { "Kode khusus satu foto bukan bagian preset." }
            config.style.logoPngBase64?.let { StampLogo.decode(it) }
            WatermarkPreset(key, clean(item.getString("name")), config, key == defaultId)
        }
        require(result.distinctBy { it.id }.size == result.size)
        require(defaultId == null || result.any { it.id == defaultId })
        result
    }

    fun save(name: String, config: ReportPhotoWatermarkConfigV1, id: String? = null): WatermarkPreset =
        synchronized(lock) {
            require(config.style.evidenceCode == null) { "Simpan desain, bukan kode khusus satu foto." }
            val current = list()
            val old = id?.let { key -> current.single { it.id == key } }
            val next = WatermarkPreset(
                id ?: UUID.randomUUID().toString(), clean(name), config, old?.isDefault == true,
            )
            require(current.none { it.id != id && it.name.equals(next.name, true) }) {
                "Nama preset sudah dipakai."
            }
            write(if (old == null) current + next else current.map { if (it.id == id) next else it })
            next
        }

    fun setDefault(id: String?) = synchronized(lock) {
        val current = list()
        require(id == null || current.any { it.id == id })
        write(current.map { it.copy(isDefault = it.id == id) })
    }

    fun delete(id: String) = synchronized(lock) {
        val current = list()
        require(current.any { it.id == id })
        write(current.filterNot { it.id == id })
    }

    private fun clean(name: String) = name.trim().also {
        require(it.length in 1..64 && it.none(Char::isISOControl)) { "Isi nama preset (1–64 karakter)." }
    }

    private fun write(next: List<WatermarkPreset>) {
        val presets = JSONArray()
        next.forEach {
            presets.put(JSONObject().put("id", it.id).put("name", it.name)
                .put("config", ReportPhotoWatermarkConfigJson.encode(it.config)))
        }
        val bytes = JSONObject().put("version", 1).put("presets", presets)
            .put("defaultId", next.firstOrNull { it.isDefault }?.id ?: JSONObject.NULL)
            .toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_BYTES) { "Arsip preset terlalu besar. Coba logo lebih kecil." }
        val out = file.startWrite()
        try {
            out.write(bytes)
            file.finishWrite(out)
        } catch (failure: Exception) {
            file.failWrite(out)
            throw failure
        }
        check(list() == next) { "Perubahan preset belum tersimpan." }
    }

    companion object {
        private val lock = Any()
        private const val MAX_BYTES = 8 * 1024 * 1024
    }
}
