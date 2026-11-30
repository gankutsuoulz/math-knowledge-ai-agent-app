package com.mathkatex.verify.data.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.mathkatex.verify.data.local.ExampleEntity
import com.mathkatex.verify.util.LogFileManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Collections

/**
 * 举一反三后台任务：进程内协程 + 完成通知。
 * 失败/被杀不会重试；v1 先保证单次使用体验。
 */
object VariantJobManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    /** 每完成一次自增，页面可据此刷新列表。 */
    private val _doneTick = MutableStateFlow(0)
    val doneTick: StateFlow<Int> = _doneTick

    fun isRunning(parentId: String): Boolean = running.contains(parentId)

    fun launch(context: Context, parent: ExampleEntity) {
        if (!running.add(parent.id)) return
        val app = context.applicationContext
        scope.launch {
            val result = VariantService.generateAndReview(parent)
            running.remove(parent.id)
            result.fold(
                onSuccess = {
                    _doneTick.value++
                    notify(app, "举一反三完成", "「${parent.question.take(18)}…」的变式已生成并入库")
                    toast(app, "变式已生成并加入例题库")
                },
                onFailure = { e ->
                    LogFileManager.logError("VariantJob", "failed: ${e.message}", e)
                    notify(app, "举一反三失败", e.message ?: "生成未通过审查，可稍后重试")
                },
            )
        }
    }

    private fun toast(context: Context, text: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        }
    }

    private fun notify(context: Context, title: String, text: String) {
        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channelId = "variant_gen"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(channelId, "举一反三", NotificationManager.IMPORTANCE_DEFAULT),
                )
            }
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(context, channelId)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(context)
            }
            val notification = builder
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .build()
            manager.notify(System.currentTimeMillis().toInt(), notification)
        } catch (e: Exception) {
            LogFileManager.logError("VariantJob", "notify failed: ${e.message}", e)
        }
    }
}
