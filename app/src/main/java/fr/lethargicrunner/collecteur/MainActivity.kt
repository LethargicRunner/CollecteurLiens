package fr.lethargicrunner.collecteur

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var info: TextView
    private lateinit var list: ListView
    private lateinit var tabList: Button
    private lateinit var tabArchive: Button
    private lateinit var btnExport: Button
    private lateinit var btnPaste: Button
    private lateinit var btnArchive: Button

    private var archiveMode = false
    private var entries: List<LinkStore.Entry> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }
        val title = TextView(this).apply {
            text = "Collecteur de liens"
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
        }
        info = TextView(this).apply { textSize = 14f; setPadding(0, pad / 2, 0, pad / 2) }

        val equal = { LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }

        val tabs = LinearLayout(this).apply { gravity = Gravity.CENTER }
        tabList = Button(this); tabArchive = Button(this)
        tabs.addView(tabList, equal()); tabs.addView(tabArchive, equal())

        val actions = LinearLayout(this).apply { gravity = Gravity.CENTER }
        btnExport = Button(this).apply { text = "Exporter" }
        btnPaste = Button(this).apply { text = "Coller" }
        btnArchive = Button(this)
        actions.addView(btnExport, equal()); actions.addView(btnPaste, equal()); actions.addView(btnArchive, equal())

        val hint = TextView(this).apply {
            text = "Trié par site, puis date, puis ordre alphabétique · appui court : copier · appui long : supprimer"
            textSize = 12f
            setPadding(0, pad / 2, 0, pad / 4)
        }
        list = ListView(this)

        root.addView(title); root.addView(info); root.addView(tabs); root.addView(actions); root.addView(hint)
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        tabList.setOnClickListener { archiveMode = false; refresh() }
        tabArchive.setOnClickListener { archiveMode = true; refresh() }

        btnExport.setOnClickListener {
            val r = LinkStore.export(this, archiveMode)
            if (r == null) toast("Rien à exporter")
            else AlertDialog.Builder(this)
                .setTitle("Export terminé")
                .setMessage("${r.second} lien(s) dans Téléchargements/CollecteurLiens :\n${r.first}")
                .setPositiveButton("OK", null).show()
        }
        btnPaste.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val text = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() ?: ""
            toast(when (LinkStore.add(this, text)) {
                LinkStore.Result.ADDED -> "✓ Lien ajouté"
                LinkStore.Result.DUPLICATE -> "Déjà dans la liste"
                LinkStore.Result.INVALID -> "Aucun lien dans le presse-papiers"
            })
            refresh()
        }
        btnArchive.setOnClickListener {
            if (entries.isEmpty()) { toast("Rien à faire"); return@setOnClickListener }
            if (!archiveMode) {
                AlertDialog.Builder(this)
                    .setMessage("Déplacer les ${entries.size} lien(s) vers l'archive ?")
                    .setPositiveButton("Archiver") { _, _ ->
                        toast("${LinkStore.archiveAll(this)} lien(s) archivé(s)"); refresh()
                    }
                    .setNegativeButton("Annuler", null).show()
            } else {
                AlertDialog.Builder(this)
                    .setMessage("Supprimer définitivement les ${entries.size} lien(s) de l'archive ?")
                    .setPositiveButton("Supprimer") { _, _ -> LinkStore.clearArchive(this); refresh() }
                    .setNegativeButton("Annuler", null).show()
            }
        }
        list.setOnItemClickListener { _, _, pos, _ ->
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("lien", entries[pos].url))
            toast("Lien copié")
        }
        list.setOnItemLongClickListener { _, _, pos, _ ->
            AlertDialog.Builder(this)
                .setMessage("Supprimer ce lien ?\n${entries[pos].url}")
                .setPositiveButton("Supprimer") { _, _ -> LinkStore.remove(this, entries[pos], archiveMode); refresh() }
                .setNegativeButton("Annuler", null).show()
            true
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        entries = LinkStore.sorted(LinkStore.load(this, archiveMode))

        list.adapter = object : ArrayAdapter<LinkStore.Entry>(this, android.R.layout.simple_list_item_2, entries) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = convertView ?: layoutInflater.inflate(android.R.layout.simple_list_item_2, parent, false)
                val e = getItem(position)!!
                v.findViewById<TextView>(android.R.id.text1).apply { text = e.url; maxLines = 2; textSize = 14f }
                v.findViewById<TextView>(android.R.id.text2).text = "${e.site} · ${LinkStore.formatDate(e.time)}"
                return v
            }
        }

        tabList.text = if (!archiveMode) "● Liste" else "Liste"
        tabArchive.text = if (archiveMode) "● Archive" else "Archive"
        btnPaste.visibility = if (archiveMode) View.GONE else View.VISIBLE
        btnArchive.text = if (archiveMode) "Vider l'archive" else "Archiver"
        info.text = "${entries.size} lien(s) " + (if (archiveMode) "archivé(s)" else "en cours") +
            " · ${LinkStore.duplicatesIgnored(this)} doublon(s) ignoré(s)"
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
