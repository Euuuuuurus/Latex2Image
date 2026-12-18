package dev.latex2image.android

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * 下拉通知栏快捷磁贴：唤起界面，拿到窗口焦点后读取剪贴板，
 * 渲染完成直接拉起图片分享面板。
 *
 * 不能直接在 TileService.onClick 里读取：点磁贴时通知栏仍持有焦点，
 * Android 10+ 会把剪贴板内容屏蔽成空值。
 */
class ClipTileService : TileService() {

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(MainActivity.EXTRA_CAPTURE_ON_FOCUS, true)
            putExtra(MainActivity.EXTRA_AUTO_SHARE, true)
        }
        openMainActivity(intent)
    }

    /** API 34(UPSIDE_DOWN_CAKE) 起只接受 PendingIntent，Intent 重载已废弃。 */
    private fun openMainActivity(intent: Intent) {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(this, 0, intent, flags)
            runCatching { startActivityAndCollapse(pi) }
                .onFailure { runCatching { startActivity(intent) } }
            return
        }
        @Suppress("DEPRECATION")
        runCatching { startActivityAndCollapse(intent) }.onFailure {
            runCatching { PendingIntent.getActivity(this, 0, intent, flags).send() }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            label = getString(R.string.app_name)
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }
}
