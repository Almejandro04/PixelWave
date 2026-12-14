package ec.pixelwave.spike

import android.service.notification.NotificationListenerService
import java.util.concurrent.CopyOnWriteArraySet

class PixelWaveNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        connectionListeners.forEach { it(true) }
    }

    override fun onListenerDisconnected() {
        connected = false
        connectionListeners.forEach { it(false) }
        super.onListenerDisconnected()
    }

    companion object {
        @Volatile
        var connected: Boolean = false
            private set

        private val connectionListeners = CopyOnWriteArraySet<(Boolean) -> Unit>()

        fun addConnectionListener(listener: (Boolean) -> Unit) {
            connectionListeners.add(listener)
            listener(connected)
        }

        fun removeConnectionListener(listener: (Boolean) -> Unit) {
            connectionListeners.remove(listener)
        }
    }
}
