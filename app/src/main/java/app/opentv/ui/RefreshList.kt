/*
 * MM IPTV — botón "Actualizar lista".
 * Basado en OpenTV (GPL-3.0-or-later); este archivo se distribuye bajo la misma licencia.
 */
package app.opentv.ui

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import app.opentv.R
import app.opentv.data.work.SyncWorker

/**
 * Vuelve a bajar la lista de canales de todos los proveedores y la guía de programación.
 * Corre en segundo plano (sigue aunque el usuario cambie de pantalla); lo que ya está cargado
 * se sigue viendo mientras tanto.
 */
@Composable
fun rememberRefreshList(): () -> Unit {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        {
            SyncWorker.refreshNow(context, force = true)
            Toast.makeText(context, context.getString(R.string.refresh_list_started), Toast.LENGTH_LONG).show()
        }
    }
}
