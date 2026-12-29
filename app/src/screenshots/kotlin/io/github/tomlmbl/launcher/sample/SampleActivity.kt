package io.github.tomlmbl.launcher.sample

import android.app.Activity
import android.app.WallpaperManager
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.widget.TextView
import java.io.File

/** What every sample app of the `screenshots` build opens: its icon and name on an empty screen. */
class SampleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            val info = packageManager.getActivityInfo(componentName, 0)
            val density = resources.displayMetrics.density
            val icon = info.loadIcon(packageManager).apply { setBounds(0, 0, (96 * density).toInt(), (96 * density).toInt()) }
            text = info.loadLabel(packageManager)
            textSize = 28f
            gravity = Gravity.CENTER_HORIZONTAL
            compoundDrawablePadding = (24 * density).toInt()
            setCompoundDrawables(null, icon, null, null)
            setPadding(0, resources.displayMetrics.heightPixels * 2 / 5, 0, 0)
        })
    }
}

/**
 * The bare wallpaper, for the README animation of the dock. Started with `--ez set true`, first replaces the home
 * screen's wallpaper with `wallpaper.png` of the app's external folder.
 */
class WallpaperActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!intent.getBooleanExtra("set", false)) return
        val image = BitmapFactory.decodeFile(File(getExternalFilesDir(null), "wallpaper.png").path) ?: return
        WallpaperManager.getInstance(this).setBitmap(image, null, true, WallpaperManager.FLAG_SYSTEM)
        Log.i("Sample", "wallpaper set")
    }
}
