package com.semsem.ai

import android.service.notification.NotificationListenerService

/**
 * Optional service. Nothing is read, stored or uploaded in 1.0.0; it exists so a
 * later version can summarise notifications the user allows.
 */
class SemsemNotificationListener : NotificationListenerService()
