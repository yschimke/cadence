package ee.schimke.cadence.devices

import android.app.Notification
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import ee.schimke.cadence.bluetooth.NowPlayingNotificationListener

/**
 * Ejects the plugged-in USB drive by pressing Eject on the system's own "drive" notification.
 *
 * Android reserves programmatic unmounting for system apps, but the notification SystemUI posts
 * for a mounted drive carries an Eject action, and an app with notification access may read active
 * notifications and fire their actions. The listener lives in its own process
 * ([ee.schimke.cadence.bluetooth.NowPlayingNotificationListener]), so the app asks it over an
 * app-private ordered broadcast and learns from the result code whether it found one.
 */
object UsbEject {
  private const val TAG = "CadenceUsbEject"
  private const val ACTION = "ee.schimke.cadence.action.EJECT_USB"

  /** SystemUI's storage notification channel (`NotificationChannels.STORAGE`, `"DSK"` in AOSP). */
  private const val STORAGE_CHANNEL = "DSK"

  /** Storage notifications are tagged with the volume id; a removable drive is `public:major,minor`. */
  private const val PUBLIC_VOLUME_TAG_PREFIX = "public:"

  /** The initial code: still set when the broadcast comes back, nothing in the listener answered. */
  private const val RESULT_NO_LISTENER = -1
  private const val RESULT_NOT_FOUND = 0
  private const val RESULT_EJECTED = 1

  /** How long a rebound listener gets to connect before asking it again. */
  private const val REBIND_WAIT_MS = 1_500L

  /** What came of [requestEject]. */
  enum class Outcome {
    /** Eject was pressed on the drive notification. */
    Ejected,
    /** The listener answered but found no single drive notification with an Eject action. */
    NoDriveNotification,
    /** Nothing answered: notification access is off, or the listener isn't connected. */
    NoListener,
  }

  /** Whether [channelId] or [tag] mark a notification as the system's removable-drive one. */
  fun isUsbStorageNotification(channelId: String?, tag: String?): Boolean =
    channelId == STORAGE_CHANNEL || tag?.startsWith(PUBLIC_VOLUME_TAG_PREFIX) == true

  /**
   * The Eject action among [actions]: the one titled [label] (the system's own translation), else
   * "Eject". Null when there isn't one, so nothing else on the notification is ever pressed.
   */
  fun findEjectAction(actions: Array<Notification.Action>?, label: String?): Notification.Action? =
    actions?.firstOrNull { action ->
      val title = action.title?.toString().orEmpty()
      title.equals("Eject", ignoreCase = true) || (label != null && title.equals(label, true))
    }

  /** The system's translated "Eject", when this Android exposes it. */
  private fun systemEjectLabel(): String? =
    runCatching {
        val resources = android.content.res.Resources.getSystem()
        val id = resources.getIdentifier("ext_media_unmount_action", "string", "android")
        if (id != 0) resources.getString(id) else null
      }
      .getOrNull()

  /** What [ejectActions] needs to know about one active notification. */
  class Candidate(val channelId: String?, val tag: String?, val actions: Array<Notification.Action>?)

  /** The Eject action of every removable-drive notification among [candidates]. */
  fun ejectActions(candidates: List<Candidate>, label: String?): List<Notification.Action> =
    candidates
      .filter { isUsbStorageNotification(it.channelId, it.tag) }
      .mapNotNull { findEjectAction(it.actions, label) }

  /**
   * Fires Eject on the drive notification in [active], but only when there is exactly one: with an
   * SD card beside the headphones the notifications don't say which drive Cadence means, and
   * ejecting the wrong one would be worse than sending the user to Storage settings. False when
   * there's none or more than one.
   */
  fun ejectFrom(active: Array<StatusBarNotification>): Boolean {
    val candidates = active.map { Candidate(it.notification?.channelId, it.tag, it.notification?.actions) }
    val label = systemEjectLabel()
    val drives = candidates.filter { isUsbStorageNotification(it.channelId, it.tag) }
    Log.i(
      TAG,
      "Drive notifications: " +
        drives.joinToString { c ->
          "${c.tag}@${c.channelId}" + c.actions.orEmpty().map { it.title }.toString()
        } + " (eject label: $label)",
    )
    val intent = ejectActions(drives, label).singleOrNull()?.actionIntent ?: return false
    return try {
      intent.send()
      true
    } catch (e: android.app.PendingIntent.CanceledException) {
      Log.w(TAG, "Eject action was cancelled", e)
      false
    }
  }

  /**
   * Called from the notification listener once it is connected: answers [requestEject] while it
   * lives. Returns the receiver to pass to [unregisterListenerReceiver].
   */
  fun registerListenerReceiver(listener: NotificationListenerService): BroadcastReceiver {
    val receiver =
      object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
          val ejected =
            runCatching { ejectFrom(listener.activeNotifications) }
              .onFailure { Log.w(TAG, "Couldn't read notifications", it) }
              .getOrDefault(false)
          resultCode = if (ejected) RESULT_EJECTED else RESULT_NOT_FOUND
        }
      }
    listener.registerReceiver(
      receiver,
      IntentFilter(ACTION),
      Context.RECEIVER_NOT_EXPORTED,
    )
    return receiver
  }

  fun unregisterListenerReceiver(listener: NotificationListenerService, receiver: BroadcastReceiver) {
    runCatching { listener.unregisterReceiver(receiver) }
  }

  /** Whether the user has given Cadence's notification listener access. */
  fun hasNotificationAccess(context: Context): Boolean =
    runCatching {
        context
          .getSystemService(NotificationManager::class.java)
          .isNotificationListenerAccessGranted(listenerComponent(context))
      }
      .getOrDefault(false)

  private fun listenerComponent(context: Context) =
    ComponentName(context, NowPlayingNotificationListener::class.java)

  /**
   * Asks the notification listener to press Eject, and reports what came of it on the main thread.
   *
   * When access is granted but nothing answers, the listener has been disconnected (Android does
   * not always rebind one after an app update, and the system may unbind it), so it is asked to
   * rebind and the request is sent once more before giving up with [Outcome.NoListener].
   */
  fun requestEject(context: Context, onOutcome: (Outcome) -> Unit) {
    send(context) { outcome ->
      if (outcome != Outcome.NoListener || !hasNotificationAccess(context)) {
        onOutcome(outcome)
        return@send
      }
      Log.i(TAG, "Notification listener isn't connected; asking it to rebind")
      runCatching { NotificationListenerService.requestRebind(listenerComponent(context)) }
        .onFailure { Log.w(TAG, "Couldn't rebind the notification listener", it) }
      Handler(Looper.getMainLooper()).postDelayed({ send(context, onOutcome) }, REBIND_WAIT_MS)
    }
  }

  private fun send(context: Context, onOutcome: (Outcome) -> Unit) {
    val result =
      object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
          onOutcome(
            when (resultCode) {
              RESULT_EJECTED -> Outcome.Ejected
              RESULT_NOT_FOUND -> Outcome.NoDriveNotification
              else -> Outcome.NoListener
            },
          )
        }
      }
    context.sendOrderedBroadcast(
      Intent(ACTION).setPackage(context.packageName),
      null,
      result,
      Handler(Looper.getMainLooper()),
      RESULT_NO_LISTENER,
      null,
      null,
    )
  }
}
