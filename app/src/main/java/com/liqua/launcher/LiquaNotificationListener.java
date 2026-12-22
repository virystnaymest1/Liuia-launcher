package com.liqua.launcher;

import android.service.notification.NotificationListenerService;

/**
 * Minimal notification-listener binding used only to authorize MediaSessionManager.
 * Liqua does not read, store, or transmit notification contents.
 */
public final class LiquaNotificationListener extends NotificationListenerService {
}
