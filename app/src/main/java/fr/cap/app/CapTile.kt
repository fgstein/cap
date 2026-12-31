package fr.cap.app

import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Bouton du volet rapide : le nombre de choses à faire, et un appui pour ouvrir la liste. */
class CapTile : TileService() {
    override fun onStartListening() {
        cap.scope.launch {
            val today = LocalDate.now()
            val n = cap.db.tasks().open().count { it.date <= today }
            launch(Dispatchers.Main) { show(n) }
        }
    }

    private fun show(n: Int) {
        val tile = qsTile ?: return
        // L'icône est le nombre lui-même : Samsung n'affiche pas toujours le texte.
        tile.icon = Icon.createWithResource(this, Notifs.icon(this, n))
        tile.label = if (n == 0) "Rien à faire" else "$n à faire"
        tile.contentDescription = if (n == 1) "1 chose à faire" else if (n == 0) "Rien à faire" else "$n choses à faire"
        tile.state = if (n == 0) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.updateTile()
    }

    override fun onClick() = if (isLocked) unlockAndRun(::open) else open()

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open() {
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(Notifs.openApp(this))
        else @Suppress("DEPRECATION") startActivityAndCollapse(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    companion object {
        private fun name(context: Context) = ComponentName(context, CapTile::class.java)

        fun update(context: Context) = requestListeningState(context, name(context))

        /** Android demande lui-même confirmation, puis place le bouton. */
        fun offer(context: Context, onResult: (String) -> Unit) = context.getSystemService(StatusBarManager::class.java).requestAddTileService(
            name(context), "Choses à faire", Icon.createWithResource(context, R.drawable.ic_cap), context.mainExecutor,
        ) { r ->
            when (r) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> { update(context); onResult("Bouton ajouté au volet") }
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> onResult("Le bouton est déjà dans le volet")
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> Unit
                else -> onResult("Ajoute-le à la main : baisse le volet, puis modifie les boutons")
            }
        }
    }
}
