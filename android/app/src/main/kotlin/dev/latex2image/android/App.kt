package dev.latex2image.android

import android.app.Application
import ru.noties.jlatexmath.JLatexMathAndroid

/**
 * 应用入口。
 *
 * jlatexmath-android 需要一次全局 init 才能加载内置字体资源（它把 .jax/.def
 * 等资源打包进 assets，靠 Context 读取）。放在 Application 里最稳。
 */
class App : Application() {

    override fun onCreate() {
        super.onCreate()
        JLatexMathAndroid.init(this)
    }
}
