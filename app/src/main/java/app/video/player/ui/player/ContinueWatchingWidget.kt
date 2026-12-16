/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.player

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import app.video.player.MainActivity
import app.video.player.R
import app.video.player.database.dao.RecentlyPlayedDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.java.KoinJavaComponent.getKoin

class ContinueWatchingWidget : AppWidgetProvider() {
  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    val pendingResult = goAsync()
    scope.launch {
      try {
        updateAllWidgets(context.applicationContext, appWidgetManager, appWidgetIds)
      } finally {
        pendingResult.finish()
      }
    }
  }

  override fun onReceive(context: Context, intent: Intent) {
    super.onReceive(context, intent)
    if (intent.action == ACTION_REFRESH) {
      val manager = AppWidgetManager.getInstance(context)
      val ids = manager.getAppWidgetIds(ComponentName(context, ContinueWatchingWidget::class.java))
      if (ids.isNotEmpty()) {
        onUpdate(context, manager, ids)
      }
    }
  }

  private suspend fun updateAllWidgets(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    val dao = runCatching { getKoin().get<RecentlyPlayedDao>() }.getOrNull()
    val recentVideos =
      runCatching {
        dao
          ?.getRecentlyPlayed(limit = 20)
          .orEmpty()
          .filter { entity ->
            val path = entity.filePath.lowercase()
            val ext = path.substringBefore('?').substringAfterLast('.', "")
            ext !in AUDIO_EXTENSIONS &&
              !path.endsWith(".m3u") &&
              !path.endsWith(".m3u8") &&
              entity.filePath.isNotBlank()
          }
          .take(3)
      }.getOrDefault(emptyList())

    val openAppIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val openAppPending =
      PendingIntent.getActivity(
        context,
        100,
        openAppIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val refreshIntent =
      Intent(context, ContinueWatchingWidget::class.java).apply {
        action = ACTION_REFRESH
      }
    val refreshPending =
      PendingIntent.getBroadcast(
        context,
        101,
        refreshIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val rowIds =
      listOf(
        Triple(R.id.cw_row_1, R.id.cw_title_1, 201),
        Triple(R.id.cw_row_2, R.id.cw_title_2, 202),
        Triple(R.id.cw_row_3, R.id.cw_title_3, 203),
      )

    for (widgetId in appWidgetIds) {
      val views = RemoteViews(context.packageName, R.layout.continue_watching_widget)
      views.setOnClickPendingIntent(R.id.cw_widget_header, openAppPending)
      views.setOnClickPendingIntent(R.id.cw_widget_empty, openAppPending)
      views.setOnClickPendingIntent(R.id.cw_widget_refresh, refreshPending)

      if (recentVideos.isEmpty()) {
        views.setViewVisibility(R.id.cw_widget_empty, View.VISIBLE)
        rowIds.forEach { (rowId, _, _) -> views.setViewVisibility(rowId, View.GONE) }
      } else {
        views.setViewVisibility(R.id.cw_widget_empty, View.GONE)
        rowIds.forEachIndexed { index, (rowId, titleId, requestCode) ->
          val item = recentVideos.getOrNull(index)
          if (item == null) {
            views.setViewVisibility(rowId, View.GONE)
          } else {
            views.setViewVisibility(rowId, View.VISIBLE)
            val title =
              item.videoTitle?.takeIf { it.isNotBlank() }
                ?: item.fileName.takeIf { it.isNotBlank() }
                ?: item.filePath.substringAfterLast('/')
            views.setTextViewText(titleId, title)
            val playIntent =
              Intent(context, PlayerActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse(item.filePath)
                putExtra("launch_source", item.launchSource ?: "normal")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
              }
            val playPending =
              PendingIntent.getActivity(
                context,
                requestCode,
                playIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
              )
            views.setOnClickPendingIntent(rowId, playPending)
          }
        }
      }

      appWidgetManager.updateAppWidget(widgetId, views)
    }
  }

  companion object {
    private const val ACTION_REFRESH = "app.video.player.ACTION_REFRESH_CONTINUE_WATCHING_WIDGET"
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val AUDIO_EXTENSIONS =
      setOf("mp3", "flac", "wav", "aac", "m4a", "ogg", "opus", "wma", "alac", "aiff", "dsf", "dff", "ape", "wv")

    fun requestUpdate(context: Context) {
      val manager = AppWidgetManager.getInstance(context)
      val ids = manager.getAppWidgetIds(ComponentName(context, ContinueWatchingWidget::class.java))
      if (ids.isNotEmpty()) {
        val intent =
          Intent(context, ContinueWatchingWidget::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
          }
        context.sendBroadcast(intent)
      }
    }
  }
}
