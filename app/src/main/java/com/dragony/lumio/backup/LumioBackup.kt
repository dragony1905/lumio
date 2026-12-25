package com.dragony.lumio.backup

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Lumio'nun bütün uygulamalarının verisini tek bir .zip dosyasına yedekler ve geri yükler.
 * Dosya, kullanıcının seçtiği yere (telefon, SD kart, kendi bulut klasörü) sistem dosya seçicisiyle yazılır;
 * Lumio hiçbir yere göndermez. Hesap oturumu (giriş jetonları) yedeğe girmez.
 */
object LumioBackup {

    private const val MANIFEST = "lumio-backup.json"
    private const val FORMAT = 1
    private val DIRS = listOf("shared_prefs", "files", "databases")

    /** Yedeğe girmeyenler: hesap oturumu ve geçici/önbellek dosyaları. */
    private fun skip(rel: String): Boolean =
        rel == "shared_prefs/lumio_account.xml" ||
            rel.startsWith("files/profileInstalled") ||
            rel.startsWith("files/PersistedInstallation") ||
            rel.contains("/.") ||
            rel.endsWith(".lck") || rel.endsWith("-journal") || rel.endsWith("-shm")

    private fun dataDir(ctx: Context): File = File(ctx.applicationInfo.dataDir)

    class Summary(val files: Int, val bytes: Long)

    fun export(ctx: Context, target: Uri): Summary {
        val root = dataDir(ctx)
        var count = 0
        var bytes = 0L
        val out = ctx.contentResolver.openOutputStream(target, "wt") ?: throw IOException("no output")
        ZipOutputStream(out.buffered()).use { zip ->
            val manifest = JSONObject()
                .put("app", "lumio")
                .put("format", FORMAT)
                .put("created", System.currentTimeMillis())
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            for (d in DIRS) {
                val dir = File(root, d)
                if (!dir.isDirectory) continue
                dir.walkTopDown().filter { it.isFile }.forEach { f ->
                    val rel = f.relativeTo(root).invariantSeparatorsPath
                    if (skip(rel)) return@forEach
                    zip.putNextEntry(ZipEntry(rel))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                    count++
                    bytes += f.length()
                }
            }
        }
        return Summary(count, bytes)
    }

    class NotABackup : Exception()

    /**
     * Önce yedeği geçici bir klasöre açıp denetler, sonra mevcut verinin yerine koyar.
     * Çağıran, hemen ardından uygulamayı yeniden başlatmalı (bellekteki ayarlar eski kalır).
     */
    fun restore(ctx: Context, source: Uri): Int {
        val root = dataDir(ctx)
        val staging = File(ctx.cacheDir, "lumio-restore")
        staging.deleteRecursively()
        staging.mkdirs()
        var hasManifest = false
        var count = 0
        val input = ctx.contentResolver.openInputStream(source) ?: throw IOException("no input")
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val name = e.name
                if (e.isDirectory) continue
                if (name == MANIFEST) {
                    val json = JSONObject(zip.readBytes().toString(Charsets.UTF_8))
                    if (json.optString("app") != "lumio" || json.optInt("format") > FORMAT) throw NotABackup()
                    hasManifest = true
                    continue
                }
                if (DIRS.none { name.startsWith("$it/") } || skip(name)) continue
                val dest = File(staging, name)
                // Zip içindeki "../" ile klasör dışına yazmayı engelle
                if (!dest.canonicalPath.startsWith(staging.canonicalPath + File.separator)) continue
                dest.parentFile?.mkdirs()
                dest.outputStream().use { zip.copyTo(it) }
                count++
            }
        }
        if (!hasManifest) {
            staging.deleteRecursively()
            throw NotABackup()
        }
        for (d in DIRS) {
            val cur = File(root, d)
            if (cur.isDirectory) {
                cur.walkBottomUp().forEach { f ->
                    val rel = f.relativeTo(root).invariantSeparatorsPath
                    if (f.isFile && !skip(rel)) f.delete()
                }
            }
            val from = File(staging, d)
            if (from.isDirectory) from.copyRecursively(cur, overwrite = true)
        }
        staging.deleteRecursively()
        return count
    }
}
