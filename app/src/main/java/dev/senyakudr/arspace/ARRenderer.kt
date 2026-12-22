package dev.senyakudr.arspace

import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import com.google.ar.core.Frame
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class ARRenderer : GLSurfaceView.Renderer {
    private var session: Session? = null
    private var textureId = -1
    private var program = 0
    private var panelProgram = 0
    private var frame: Frame? = null
    private var anchor: com.google.ar.core.Anchor? = null
    private var width = 1
    private var height = 1
    private lateinit var quad: FloatBuffer
    private lateinit var panel: FloatBuffer
    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)

    fun setSession(value: Session) { session = value }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.02f, 0.03f, 0.06f, 1f)
        textureId = createCameraTexture()
        session?.setCameraTextureName(textureId)
        program = link(CAMERA_VERTEX, CAMERA_FRAGMENT)
        panelProgram = link(PANEL_VERTEX, PANEL_FRAGMENT)
        quad = buffer(floatArrayOf(-1f,-1f,0f,0f, 1f,-1f,1f,0f, -1f,1f,0f,1f, 1f,1f,1f,1f))
        panel = buffer(floatArrayOf(-0.72f,0f,-0.42f, 0.72f,0f,-0.42f, -0.72f,0f,0.42f, 0.72f,0f,0.42f))
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w; height = h
        GLES20.glViewport(0, 0, w, h)
        session?.setDisplayGeometry(0, w, h)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val s = session ?: return
        try {
            s.setCameraTextureName(textureId)
            val f = s.update()
            frame = f
            drawCamera()
            if (f.camera.trackingState == TrackingState.TRACKING) {
                f.camera.getProjectionMatrix(projection, 0, 0.1f, 100f)
                f.camera.getViewMatrix(view, 0)
                anchor?.let { a ->
                    if (a.trackingState == TrackingState.TRACKING) drawPanel(a)
                    else { a.detach(); anchor = null }
                }
            }
        } catch (_: Throwable) { }
    }

    fun placeAt(x: Float, y: Float, w: Float, h: Float) {
        val f = frame ?: return
        try {
            val hits = f.hitTest(x, y)
            val hit = hits.firstOrNull { result ->
                val trackable = result.trackable
                trackable is com.google.ar.core.Plane &&
                    trackable.type == com.google.ar.core.Plane.Type.VERTICAL &&
                    trackable.isPoseInPolygon(result.hitPose)
            }
            if (hit != null) {
                anchor?.detach()
                anchor = hit.createAnchor()
            }
        } catch (_: Throwable) { }
    }

    private fun drawCamera() {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uTexture"), 0)
        val pos = GLES20.glGetAttribLocation(program, "aPosition")
        val uv = GLES20.glGetAttribLocation(program, "aUv")
        quad.position(0); GLES20.glEnableVertexAttribArray(pos); GLES20.glVertexAttribPointer(pos,2,GLES20.GL_FLOAT,false,16,quad)
        quad.position(2); GLES20.glEnableVertexAttribArray(uv); GLES20.glVertexAttribPointer(uv,2,GLES20.GL_FLOAT,false,16,quad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4)
        GLES20.glDisableVertexAttribArray(pos); GLES20.glDisableVertexAttribArray(uv)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun drawPanel(a: com.google.ar.core.Anchor) {
        a.pose.toMatrix(model,0)
        android.opengl.Matrix.multiplyMM(mvp,0,view,0,model,0)
        android.opengl.Matrix.multiplyMM(mvp,0,projection,0,mvp,0)
        GLES20.glUseProgram(panelProgram)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(panelProgram,"uMvp"),1,false,mvp,0)
        val pos=GLES20.glGetAttribLocation(panelProgram,"aPosition")
        panel.position(0); GLES20.glEnableVertexAttribArray(pos)
        GLES20.glVertexAttribPointer(pos,3,GLES20.GL_FLOAT,false,0,panel)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(panelProgram,"uColor"),0.08f,0.14f,0.28f,0.88f)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4)
        GLES20.glDisableVertexAttribArray(pos)
    }

    private fun createCameraTexture(): Int {
        val ids=IntArray(1); GLES20.glGenTextures(1,ids,0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,ids[0])
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    private fun link(vs:String,fs:String):Int {
        fun shader(type:Int,src:String):Int { val id=GLES20.glCreateShader(type); GLES20.glShaderSource(id,src); GLES20.glCompileShader(id); return id }
        val p=GLES20.glCreateProgram(); GLES20.glAttachShader(p,shader(GLES20.GL_VERTEX_SHADER,vs)); GLES20.glAttachShader(p,shader(GLES20.GL_FRAGMENT_SHADER,fs)); GLES20.glLinkProgram(p); return p
    }
    private fun buffer(data:FloatArray):FloatBuffer = ByteBuffer.allocateDirect(data.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(data); position(0) }

    companion object {
        private const val CAMERA_VERTEX = "attribute vec4 aPosition; attribute vec2 aUv; varying vec2 vUv; void main(){gl_Position=aPosition;vUv=aUv;}"
        private const val CAMERA_FRAGMENT = "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 vUv; uniform samplerExternalOES uTexture; void main(){gl_FragColor=texture2D(uTexture,vUv);}"
        private const val PANEL_VERTEX = "attribute vec3 aPosition; uniform mat4 uMvp; void main(){gl_Position=uMvp*vec4(aPosition,1.0);}"
        private const val PANEL_FRAGMENT = "precision mediump float; uniform vec4 uColor; void main(){gl_FragColor=uColor;}"
    }
}
