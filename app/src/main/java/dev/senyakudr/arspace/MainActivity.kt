package dev.senyakudr.arspace

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlin.math.max

class MainActivity : Activity() {
    private var session: Session? = null
    private lateinit var arView: ARSurfaceView
    private lateinit var root: FrameLayout
    private lateinit var appWindow: LinearLayout
    private lateinit var status: TextView
    private var resumed = false
    private var appWindowOpen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        buildUi()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            initializeAr()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 41)
        }
    }

    private fun panelBackground(): GradientDrawable = GradientDrawable().apply {
        setColor(Color.argb(226, 18, 24, 39))
        cornerRadius = dp(22).toFloat()
        setStroke(dp(1), Color.argb(100, 160, 190, 255))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun label(value: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun buildUi() {
        root = FrameLayout(this)
        arView = ARSurfaceView(this)
        root.addView(arView, FrameLayout.LayoutParams(-1, -1))

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(12))
            background = panelBackground()
        }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(label("AR SPACE", 15f, Color.WHITE, true))
        status = label("Запуск дополненной реальности…", 11f, Color.rgb(174, 190, 220))
        brand.addView(status)
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        val menuButton = pillButton("Меню") { toggleApps() }
        top.addView(menuButton)
        val topParams = FrameLayout.LayoutParams(-1, -2, Gravity.TOP)
        topParams.setMargins(dp(14), dp(28), dp(14), 0)
        root.addView(top, topParams)

        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = panelBackground()
        }
        dock.addView(pillButton("⌂  Главная") { showHomeWindow() })
        dock.addView(pillButton("▦  Приложения") { toggleApps() })
        dock.addView(pillButton("＋  Разместить") {
            arView.requestPlacement()
            status.text = "Наведите на плоскость и коснитесь её"
        })
        val dockParams = FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        dockParams.setMargins(dp(10), 0, dp(10), dp(22))
        root.addView(dock, dockParams)

        appWindow = createWindow("Приложения", "Выберите приложение для запуска")
        val appScroll = ScrollView(this)
        val appList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        appScroll.addView(appList)
        appWindow.addView(appScroll, LinearLayout.LayoutParams(-1, dp(300)))
        loadApps(appList)
        appWindow.visibility = View.GONE
        addFloatingWindow(appWindow, Gravity.CENTER, 0, -dp(12))

        showHomeWindow()
        setContentView(root)
    }

    private fun pillButton(textValue: String, action: () -> Unit): Button =
        Button(this).apply {
            text = textValue
            textSize = 12f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.argb(190, 55, 75, 112))
                cornerRadius = dp(30).toFloat()
            }
            setPadding(dp(10), 0, dp(10), 0)
            setOnClickListener { action() }
        }

    private fun createWindow(title: String, subtitle: String): LinearLayout {
        val window = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(16))
            background = panelBackground()
            elevation = dp(18).toFloat()
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(label(title, 18f, Color.WHITE, true))
        titles.addView(label(subtitle, 11f, Color.rgb(170, 185, 215)))
        header.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(pillButton("—") { window.visibility = View.GONE })
        header.addView(pillButton("×") { root.removeView(window) })
        header.setOnTouchListener(DragListener(window))
        window.addView(header)
        val divider = View(this).apply { setBackgroundColor(Color.argb(70, 180, 200, 255)) }
        val dividerParams = LinearLayout.LayoutParams(-1, dp(1))
        dividerParams.setMargins(0, dp(12), 0, dp(12))
        window.addView(divider, dividerParams)
        return window
    }

    private fun addFloatingWindow(window: View, gravity: Int, x: Int, y: Int) {
        val params = FrameLayout.LayoutParams(dp(330), -2, gravity)
        params.setMargins(dp(18) + x, dp(90) + y, dp(18) - x, dp(100) - y)
        root.addView(window, params)
    }

    private fun showHomeWindow() {
        if (root.findViewWithTag<View>("home_window") != null) return
        val home = createWindow("Добро пожаловать", "Ваше пространство начинается здесь")
        home.tag = "home_window"
        home.addView(label("Смешанная реальность", 15f, Color.rgb(210, 224, 255), true))
        home.addView(label("Найдите плоскость камерой, разместите виртуальную панель и открывайте приложения из меню.", 13f, Color.LTGRAY))
        val action = pillButton("Разместить панель в комнате") {
            arView.requestPlacement()
            status.text = "Коснитесь обнаруженной поверхности"
        }
        val p = LinearLayout.LayoutParams(-1, dp(48))
        p.topMargin = dp(16)
        home.addView(action, p)
        addFloatingWindow(home, Gravity.CENTER, 0, -dp(10))
    }

    private fun toggleApps() {
        appWindowOpen = !appWindowOpen
        appWindow.visibility = if (appWindowOpen) View.VISIBLE else View.GONE
    }

    private fun loadApps(list: LinearLayout) {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = packageManager.queryIntentActivities(launcher, PackageManager.MATCH_ALL)
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        for (info in resolved) {
            val labelText = info.loadLabel(packageManager).toString()
            val row = TextView(this).apply {
                text = "▣   $labelText"
                textSize = 15f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(12), dp(12), dp(12))
                background = GradientDrawable().apply {
                    setColor(Color.argb(100, 75, 95, 135))
                    cornerRadius = dp(12).toFloat()
                }
                setOnClickListener {
                    val launch = packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)
                    if (launch != null) {
                        try { startActivity(launch) }
                        catch (_: Exception) { Toast.makeText(this@MainActivity, "Не удалось открыть приложение", Toast.LENGTH_SHORT).show() }
                    }
                }
            }
            val params = LinearLayout.LayoutParams(-1, dp(48))
            params.bottomMargin = dp(7)
            list.addView(row, params)
        }
        if (resolved.isEmpty()) list.addView(label("Приложения не найдены", 13f, Color.LTGRAY))
    }

    private inner class DragListener(private val target: View) : View.OnTouchListener {
        private var startX = 0f
        private var startY = 0f
        private var initialX = 0
        private var initialY = 0
        override fun onTouch(v: View, event: MotionEvent): Boolean {
            val params = target.layoutParams as? FrameLayout.LayoutParams ?: return false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX; startY = event.rawY
                    initialX = params.leftMargin; initialY = params.topMargin
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.gravity = Gravity.TOP or Gravity.START
                    params.leftMargin = max(0, initialX + (event.rawX - startX).toInt())
                    params.topMargin = max(dp(70), initialY + (event.rawY - startY).toInt())
                    target.layoutParams = params
                    return true
                }
            }
            return event.action == MotionEvent.ACTION_UP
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
                createdSession.configure(config)
            }
            arView.setSession(session!!)
            if (resumed) { arView.onResume(); session?.resume() }
            status.text = "AR готов · Осматривайте комнату"
        } catch (e: Exception) {
            status.text = "AR недоступен: ${e.message ?: e.javaClass.simpleName}"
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
}
