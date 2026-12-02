package fr.lethargicrunner.collecteur

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Deux listes internes (source de vérité) :
 *  - liens.tsv   : la liste en cours
 *  - archive.tsv : les anciens liens (on y déplace la liste quand on l'archive)
 * Chaque ligne : "horodatage<TAB>url". Le site d'origine est déduit de l'url.
 *
 * Deux fichiers visibles (miroirs, triés, réécrits à chaque changement) dans Téléchargements/CollecteurLiens/ :
 *  - liens.csv et archive.csv
 * Format CSV : lien,site,date  (le lien est la 1re colonne).
 *
 * Anti-doublons : un lien est refusé s'il existe déjà dans la liste OU dans l'archive.
 * Tri : site d'origine, puis jour d'ajout (du plus ancien au plus récent), puis ordre alphabétique du lien.
 */
object LinkStore {

    data class Entry(val time: Long, val url: String) {
        val site: String get() = siteOf(url)
    }

    enum class Result { ADDED, DUPLICATE, INVALID }

    private const val LIST_FILE = "liens.tsv"
    private const val ARCHIVE_FILE = "archive.tsv"
    private const val PREFS = "collecteur"
    private const val KEY_DUPES = "doublons_ignores"
    private const val VISIBLE_DIR = "CollecteurLiens"

    private val URL_REGEX = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)
    private val TRACKING = setOf(
        "fbclid", "gclid", "si", "feature", "igsh", "igshid",
        "is_from_webapp", "sender_device", "_t", "_r", "pp", "ref", "ref_src"
    )

    private fun file(ctx: Context, archive: Boolean) =
        File(ctx.filesDir, if (archive) ARCHIVE_FILE else LIST_FILE)

    // ---------- analyse des liens ----------

    fun extractUrl(raw: String): String? {
        val m = URL_REGEX.find(raw) ?: return null
        return m.value.trimEnd(')', ']', '"', '\'', '.', ',', ';', '!')
    }

    /** Clé de comparaison : deux liens qui pointent vers le même contenu ont la même clé. */
    fun keyOf(url: String): String {
        val u = try { Uri.parse(url.trim()) } catch (e: Exception) { return url.trim().lowercase() }
        val host = (u.host ?: "").lowercase().removePrefix("www.").removePrefix("m.")
        val path = (u.path ?: "").trimEnd('/')

        if (host == "youtu.be") return "youtube:" + path.trimStart('/')
        if (host.endsWith("youtube.com")) {
            val v = u.getQueryParameter("v")
            if (path == "/watch" && v != null) return "youtube:$v"
            if (path.startsWith("/shorts/")) return "youtube:" + path.removePrefix("/shorts/")
        }

        val params = try { u.queryParameterNames } catch (e: Exception) { emptySet<String>() }
        val query = params
            .filter { !it.startsWith("utm_") && it.lowercase() !in TRACKING }
            .sorted()
            .joinToString("&") { name -> name + "=" + (u.getQueryParameter(name) ?: "") }

        return host + path + (if (query.isNotEmpty()) "?$query" else "")
    }

    /** Site d'origine, ex. "youtube.com", "tiktok.com". */
    fun siteOf(url: String): String {
        val host = try { Uri.parse(url.trim()).host } catch (e: Exception) { null }
            ?.lowercase() ?: return "inconnu"
        if (host == "youtu.be") return "youtube.com"
        if (host.matches(Regex("[0-9.]+")) || host.contains(':')) return host
        val p = host.split('.')
        if (p.size <= 2) return host
        val last = p[p.size - 1]
        val before = p[p.size - 2]
        return if (last.length == 2 && before.length <= 3) p.takeLast(3).joinToString(".")
        else p.takeLast(2).joinToString(".")
    }

    // ---------- tri ----------

    private fun dayOf(time: Long): Long = (time + TimeZone.getDefault().getOffset(time)) / 86_400_000L

    fun sorted(list: List<Entry>): List<Entry> =
        list.sortedWith(compareBy<Entry>({ it.site }, { dayOf(it.time) }, { it.url.lowercase() }))

    fun formatDate(time: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(time))

    // ---------- lecture / écriture ----------

    @Synchronized
    fun load(ctx: Context, archive: Boolean = false): List<Entry> {
        val f = file(ctx, archive)
        if (!f.exists()) return emptyList()
        return f.readLines().mapNotNull { line ->
            val parts = line.split('\t', limit = 2)
            if (parts.size == 2) Entry(parts[0].toLongOrNull() ?: 0L, parts[1]) else null
        }
    }

    private fun writeAll(ctx: Context, archive: Boolean, entries: List<Entry>) {
        file(ctx, archive).writeText(entries.joinToString("") { "${it.time}\t${it.url}\n" })
    }

    @Synchronized
    fun add(ctx: Context, raw: String): Result {
        val url = extractUrl(raw) ?: return Result.INVALID
        val key = keyOf(url)
        val known = load(ctx, false) + load(ctx, true)
        if (known.any { keyOf(it.url) == key }) {
            val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            p.edit().putInt(KEY_DUPES, p.getInt(KEY_DUPES, 0) + 1).apply()
            return Result.DUPLICATE
        }
        file(ctx, false).appendText("${System.currentTimeMillis()}\t$url\n")
        mirror(ctx)
        return Result.ADDED
    }

    @Synchronized
    fun remove(ctx: Context, entry: Entry, archive: Boolean) {
        writeAll(ctx, archive, load(ctx, archive).filter { !(it.time == entry.time && it.url == entry.url) })
        mirror(ctx)
    }

    /** Déplace tous les liens de la liste vers l'archive. Retourne le nombre de liens déplacés. */
    @Synchronized
    fun archiveAll(ctx: Context): Int {
        val current = load(ctx, false)
        if (current.isEmpty()) return 0
        file(ctx, true).appendText(current.joinToString("") { "${it.time}\t${it.url}\n" })
        file(ctx, false).delete()
        mirror(ctx)
        return current.size
    }

    @Synchronized
    fun clearArchive(ctx: Context) {
        file(ctx, true).delete()
        mirror(ctx)
    }

    fun duplicatesIgnored(ctx: Context): Int =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_DUPES, 0)

    // ---------- CSV visibles ----------

    private fun csvField(s: String) =
        if (s.contains(',') || s.contains('"') || s.contains('\n')) "\"" + s.replace("\"", "\"\"") + "\"" else s

    private fun toCsv(entries: List<Entry>): String {
        val seen = HashSet<String>()
        return sorted(entries).filter { seen.add(keyOf(it.url)) }
            .joinToString("") { "${csvField(it.url)},${csvField(it.site)},${formatDate(it.time)}\n" }
    }

    /** Écrit (ou réécrit) un fichier dans Téléchargements/CollecteurLiens/. */
    private fun writeVisible(ctx: Context, name: String, content: String): Boolean {
        return try {
            val resolver: ContentResolver = ctx.contentResolver
            val coll = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val rel = Environment.DIRECTORY_DOWNLOADS + "/" + VISIBLE_DIR + "/"
            var found: Uri? = null
            resolver.query(
                coll, arrayOf(MediaStore.Downloads._ID),
                "${MediaStore.Downloads.DISPLAY_NAME}=? AND ${MediaStore.Downloads.RELATIVE_PATH}=?",
                arrayOf(name, rel), null
            )?.use { c -> if (c.moveToFirst()) found = ContentUris.withAppendedId(coll, c.getLong(0)) }
            val uri = found ?: resolver.insert(coll, ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "text/csv")
                put(MediaStore.Downloads.RELATIVE_PATH, rel)
            }) ?: return false
            resolver.openOutputStream(uri, "wt")?.use { it.write(content.toByteArray(Charsets.UTF_8)) } != null
        } catch (e: Exception) {
            false
        }
    }

    /** Met à jour les deux fichiers "en continu" : liens.csv et archive.csv. */
    private fun mirror(ctx: Context) {
        writeVisible(ctx, "liens.csv", toCsv(load(ctx, false)))
        writeVisible(ctx, "archive.csv", toCsv(load(ctx, true)))
    }

    /**
     * Export à la demande : fichier daté (date/heure de l'export) dans Téléchargements/CollecteurLiens/.
     * Liste : liens_AAAAMMJJ_HHMMSS.csv — Archive : archive_AAAAMMJJ_HHMMSS.csv
     */
    @Synchronized
    fun export(ctx: Context, archive: Boolean): Pair<String, Int>? {
        val entries = load(ctx, archive)
        if (entries.isEmpty()) return null
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = (if (archive) "archive_" else "liens_") + stamp + ".csv"
        val csv = toCsv(entries)
        if (!writeVisible(ctx, name, csv)) return null
        return name to csv.lines().count { it.isNotEmpty() }
    }
}
