package dev.senyakudr.arspace

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private var session: Session? = null
    private lateinit var arView: ARSurfaceView
    private lateinit var appPanel: LinearLayout
    private lateinit var status: TextView
    private var resumed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 12, 22)
        window.navigationBarColor = Color.rgb(8, 12, 22)
        buildUi()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            initializeAr()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 41)
        }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(8, 12, 22))
        }
        arView = ARSurfaceView(this)
        root.addView(arView, LinearLayout.LayoutParams(-1, 0, 1f))

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 12, 16, 14)
            setBackgroundColor(Color.rgb(15, 21, 36))
        }
        status = TextView(this).apply {
            text = "AR Space · Наведите камеру на поверхность и коснитесь экрана"
            setTextColor(Color.WHITE)
            textSize = 13f
        }
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val place = Button(this).apply {
            text = "Разместить панель"
            setOnClickListener {
                arView.requestPlacement()
                status.text = "Коснитесь обнаруженной поверхности в камере"
            }
        }
        val apps = Button(this).apply {
            text = "Приложения"
            setOnClickListener { appPanel.visibility = if (appPanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE }
        }
        controls.addView(place, LinearLayout.LayoutParams(0, -2, 1f))
        controls.addView(apps, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(status)
        bar.addView(controls)

        appPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 8, 14, 12)
            setBackgroundColor(Color.rgb(22, 30, 48))
            visibility = View.GONE
        }
        val title = TextView(this).apply {
            text = "Установленные приложения"
            setTextColor(Color.WHITE); textSize = 16f; typeface = Typeface.DEFAULT_BOLD
        }
        appPanel.addView(title)
        val scroll = android.widget.ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        appPanel.addView(scroll, LinearLayout.LayoutParams(-1, 260))
        loadApps(list)

        root.addView(appPanel, LinearLayout.LayoutParams(-1, -2))
        root.addView(bar)
        setContentView(root)
    }

    private fun loadApps(list: LinearLayout) {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = packageManager.queryIntentActivities(launcher, PackageManager.MATCH_ALL)
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        for (info in resolved) {
            val label = info.loadLabel(packageManager).toString()
            val row = Button(this).apply {
                text = label
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setOnClickListener {
                    val launch = packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)
                    if (launch != null) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(launch)
                    } else Toast.makeText(this@MainActivity, "Для этого приложения нет обычного способа запуска", Toast.LENGTH_SHORT).show()
                }
            }
            list.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
        if (resolved.isEmpty()) {
            list.addView(TextView(this).apply { text = "Приложения не найдены"; setTextColor(Color.LTGRAY) })
        }
    }

    private fun initializeAr() {
        try {
            when (ArCoreApk.getInstance().requestInstall(this, session == null)) {
                ArCoreApk.InstallStatus.INSTALL_REQUESTED -> return
                ArCoreApk.InstallStatus.INSTALLED -> Unit
            }
            if (session == null) {
                val createdSession = Session(this)
                session = createdSession
                val config = Config(createdSession)
                config.updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                config.planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                session!!.configure(config)
            }
            arView.setSession(session!!)
            if (resumed) { arView.onResume(); session?.resume() }
            status.text = "AR готов · Медленно перемещайте телефон, чтобы обнаружить поверхность"
        } catch (e: Exception) {
            status.text = "Не удалось запустить AR: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            if (session == null) initializeAr() else try { session?.resume(); arView.onResume() } catch (e: Exception) {
                status.text = "AR недоступен: ${e.message}"
            }
        }
    }

    override fun onPause() {
        resumed = false
        arView.onPause()
        session?.pause()
        super.onPause()
    }

    override fun onDestroy() {
        session?.close()
        session = null
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) initializeAr()
        else status.text = "Для AR Space необходимо разрешить доступ к камере"
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }
}
