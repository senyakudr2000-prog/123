package dev.senyakudr.arspace

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import com.google.ar.core.Session

class ARSurfaceView(context: Context) : GLSurfaceView(context) {
    private val arRenderer = ARRenderer()
    private var session: Session? = null
    @Volatile private var placeRequested = false

    init {
        setEGLContextClientVersion(2)
        setPreserveEGLContextOnPause(true)
        setRenderer(arRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun setSession(value: Session) {
        session = value
        queueEvent { arRenderer.setSession(value) }
    }

    fun requestPlacement() { placeRequested = true }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val x = event.x
            val y = event.y
            queueEvent {
                if (placeRequested) {
                    arRenderer.placeAt(x, y, width.toFloat(), height.toFloat())
                    placeRequested = false
                } else {
                    arRenderer.placeAt(x, y, width.toFloat(), height.toFloat())
                }
            }
            return true
        }
        return true
    }
}
