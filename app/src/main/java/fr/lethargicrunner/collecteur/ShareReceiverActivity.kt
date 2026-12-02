package fr.lethargicrunner.collecteur

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/** Apparaît dans le menu Partager. Pas d'interface : enregistre le lien, affiche une bulle, se ferme. */
class ShareReceiverActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = if (intent?.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT) else null
        val message = when (if (text != null) LinkStore.add(this, text) else LinkStore.Result.INVALID) {
            LinkStore.Result.ADDED -> "✓ Lien ajouté (${LinkStore.load(this).size})"
            LinkStore.Result.DUPLICATE -> "Déjà dans la liste"
            LinkStore.Result.INVALID -> "Aucun lien trouvé"
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }
}
