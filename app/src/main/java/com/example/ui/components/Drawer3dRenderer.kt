package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.TextureView
import android.view.View
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.util.Calendar
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.egl.EGLSurface
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Immutable palette snapshot passed from Compose MaterialTheme to the native OpenGL ES PBR renderer.
 */
data class Drawer3dPalette(
    val isDark: Boolean,
    val dresserTopHighlight: Color,
    val dresserMid: Color,
    val dresserSideShadow: Color,
    val dresserGroove: Color,
    val knobColor: Color,
    val knobHighlight: Color,
    val knobShadow: Color,
    val badgeColor: Color,
    val badgeHighlight: Color,
    val badgeShadow: Color,
    val badgeIconColor: Color,
    val clockCasingColor: Color,
    val clockCasingHighlight: Color,
    val clockCasingShadow: Color,
    val clockTopBtnHighlight: Color,
    val clockTopBtnColor: Color,
    val clockTopBtnShadow: Color,
    val clockNeckColor: Color,
    val clockSideBtnHighlight: Color,
    val clockSideBtnColor: Color,
    val clockSideBtnShadow: Color,
    val clockDialTop: Color,
    val clockDialMid: Color,
    val clockDialBottom: Color,
    val clockHandColor: Color
)

/**
 * Pre-rendered 0-degree OpenGL ES 3D snapshot used for instant zero-blank Frame 0 presentation
 * while the live interactive TextureView attaches (~2-4ms).
 */
data class Drawer3dSnapshot(
    val palette: Drawer3dPalette,
    val imageBitmap: ImageBitmap
)

/**
 * Transparent hardware-accelerated TextureView hosting our OpenGL ES 2.0 Studio PBR 3D Drawer scene.
 * Attaches instantaneously to the persistent pre-warmed [Drawer3dEngine] with zero cold shader
 * compilation, zero mesh rebuilds, and zero main-thread blocking on teardown.
 */
class Drawer3dTextureView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {

    private var attachedSurface: SurfaceTexture? = null
    private var currentYawDeg: Float = 0f
    private var currentBadgeSpinDeg: Float = 0f
    private val clockCalendar: Calendar = Calendar.getInstance()
    private var currentClockHourCwDeg: Float = 0f
    private var currentClockMinuteCwDeg: Float = 0f
    private var currentPalette: Drawer3dPalette? = null
    private var firstFrameNotified: Boolean = false
    private var onFirstFramePresented: (() -> Unit)? = null

    private var spinLoopRunning: Boolean = false
    private var spinLastFrameNanos: Long = 0L

    private fun syncClockHandsToDeviceTime() {
        val (hourCw, minuteCw) = currentDeviceTimeAngles(clockCalendar)
        currentClockHourCwDeg = hourCw
        currentClockMinuteCwDeg = minuteCw
    }

    private val spinFrameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!spinLoopRunning) return
            val surface = attachedSurface
            if (surface == null) {
                spinLoopRunning = false
                spinLastFrameNanos = 0L
                return
            }
            if (spinLastFrameNanos == 0L) {
                spinLastFrameNanos = frameTimeNanos
            } else {
                val dtSec = ((frameTimeNanos - spinLastFrameNanos) * 1e-9).coerceIn(0.0, 0.05)
                spinLastFrameNanos = frameTimeNanos
                currentBadgeSpinDeg = ((currentBadgeSpinDeg + dtSec * BADGE_SPIN_DEG_PER_SEC) % 360.0).toFloat()
                syncClockHandsToDeviceTime()
                Drawer3dEngine.updateAnimations(
                    surface = surface,
                    badgeSpinDeg = currentBadgeSpinDeg,
                    clockHourCwDeg = currentClockHourCwDeg,
                    clockMinuteCwDeg = currentClockMinuteCwDeg
                )
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    init {
        isOpaque = false
        syncClockHandsToDeviceTime()
        surfaceTextureListener = this
    }

    private fun startBadgeSpinLoop() {
        if (spinLoopRunning || attachedSurface == null) return
        spinLoopRunning = true
        spinLastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(spinFrameCallback)
    }

    private fun stopBadgeSpinLoop() {
        if (!spinLoopRunning) return
        spinLoopRunning = false
        spinLastFrameNanos = 0L
        Choreographer.getInstance().removeFrameCallback(spinFrameCallback)
    }

    fun setOnFirstFramePresented(listener: (() -> Unit)?) {
        onFirstFramePresented = listener
        if (firstFrameNotified) {
            listener?.invoke()
        }
    }

    fun updateYaw(yawDeg: Float) {
        if (abs(currentYawDeg - yawDeg) > 0.001f) {
            currentYawDeg = yawDeg
            attachedSurface?.let { surface ->
                Drawer3dEngine.updateYaw(surface, yawDeg)
            }
        }
    }

    fun updatePalette(palette: Drawer3dPalette) {
        if (currentPalette != palette) {
            currentPalette = palette
            attachedSurface?.let { surface ->
                Drawer3dEngine.updatePalette(surface, palette)
            }
        }
    }

    fun updateState(yawDeg: Float, palette: Drawer3dPalette) {
        val yawChanged = abs(currentYawDeg - yawDeg) > 0.001f
        val paletteChanged = currentPalette != palette
        currentYawDeg = yawDeg
        currentPalette = palette
        val surface = attachedSurface ?: return
        if (paletteChanged) {
            Drawer3dEngine.updatePalette(surface, palette)
        }
        if (yawChanged) {
            Drawer3dEngine.updateYaw(surface, yawDeg)
        }
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        attachedSurface = surface
        firstFrameNotified = false
        currentBadgeSpinDeg = 0f
        syncClockHandsToDeviceTime()
        Drawer3dEngine.attachSurface(
            surface = surface,
            width = width,
            height = height,
            yawDeg = currentYawDeg,
            badgeSpinDeg = currentBadgeSpinDeg,
            clockHourCwDeg = currentClockHourCwDeg,
            clockMinuteCwDeg = currentClockMinuteCwDeg,
            palette = currentPalette,
            onFirstFrameSwapped = {
                post {
                    if (attachedSurface === surface && !firstFrameNotified) {
                        firstFrameNotified = true
                        onFirstFramePresented?.invoke()
                    }
                }
            }
        )
        if (windowVisibility == View.VISIBLE) {
            startBadgeSpinLoop()
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        if (attachedSurface === surface) {
            Drawer3dEngine.resizeSurface(surface, width, height)
        }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        stopBadgeSpinLoop()
        if (attachedSurface === surface) {
            attachedSurface = null
        }
        firstFrameNotified = false
        // Return false and release SurfaceTexture asynchronously on the GL thread strictly after
        // eglDestroySurface — zero UI thread blocking and zero BufferQueue race conditions.
        Drawer3dEngine.detachSurface(surface, releaseWhenDone = true)
        return false
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
        if (attachedSurface === surface && !firstFrameNotified) {
            firstFrameNotified = true
            onFirstFramePresented?.invoke()
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == View.VISIBLE && attachedSurface != null) {
            startBadgeSpinLoop()
        } else {
            stopBadgeSpinLoop()
        }
    }

    override fun onDetachedFromWindow() {
        stopBadgeSpinLoop()
        val surface = attachedSurface
        if (surface != null) {
            attachedSurface = null
            Drawer3dEngine.detachSurface(surface, releaseWhenDone = false)
        }
        super.onDetachedFromWindow()
    }

    companion object {
        // Gentle, silky-smooth rotation (~25.7s per full 360° revolution)
        private const val BADGE_SPIN_DEG_PER_SEC = 14.0

        internal fun currentDeviceTimeAngles(calendar: Calendar = Calendar.getInstance()): Pair<Float, Float> {
            calendar.timeInMillis = System.currentTimeMillis()
            val hour12 = calendar.get(Calendar.HOUR)
            val minute = calendar.get(Calendar.MINUTE)
            val secFrac = calendar.get(Calendar.SECOND) + calendar.get(Calendar.MILLISECOND) / 1000f
            val minuteCw = ((minute + secFrac / 60f) * 6f) % 360f
            val hourCw = ((hour12 + (minute + secFrac / 60f) / 60f) * 30f) % 360f
            return hourCw to minuteCw
        }
    }
}

private class MeshData(
    val vertices: FloatArray, // Interleaved: pos(3), normal(3), uv(2) => 8 floats/vertex
    val indices: ShortArray
)

private class GpuMesh(mesh: MeshData) {
    val vboId: Int
    val iboId: Int
    val indexCount: Int = mesh.indices.size

    init {
        val buffers = IntArray(2)
        GLES20.glGenBuffers(2, buffers, 0)
        vboId = buffers[0]
        iboId = buffers[1]

        val vBuf: FloatBuffer = ByteBuffer.allocateDirect(mesh.vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(mesh.vertices)
        vBuf.position(0)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, mesh.vertices.size * 4, vBuf, GLES20.GL_STATIC_DRAW)

        val iBuf: ShortBuffer = ByteBuffer.allocateDirect(mesh.indices.size * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .put(mesh.indices)
        iBuf.position(0)

        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, iboId)
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, mesh.indices.size * 2, iBuf, GLES20.GL_STATIC_DRAW)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    fun draw(aPos: Int, aNormal: Int, aUv: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, iboId)

        val stride = 8 * 4
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, stride, 0)

        if (aNormal >= 0) {
            GLES20.glEnableVertexAttribArray(aNormal)
            GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, stride, 3 * 4)
        }
        if (aUv >= 0) {
            GLES20.glEnableVertexAttribArray(aUv)
            GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, stride, 6 * 4)
        }

        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, 0)

        GLES20.glDisableVertexAttribArray(aPos)
        if (aNormal >= 0) GLES20.glDisableVertexAttribArray(aNormal)
        if (aUv >= 0) GLES20.glDisableVertexAttribArray(aUv)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    fun release() {
        val buffers = intArrayOf(vboId, iboId)
        GLES20.glDeleteBuffers(2, buffers, 0)
    }
}

/**
 * Persistent process-wide OpenGL ES 2.0 3D Drawer rendering engine.
 *
 * Pre-warms EGL, compiles all 3 GLSL shader programs, builds & uploads all 16 procedural 3D meshes,
 * caches mipmapped badge textures, and renders an exact offscreen 0-degree snapshot ONCE in the
 * background at app launch. When the Save Parking Spot bottom sheet opens, the 0-degree 3D drawer
 * is already visible on Frame 0 (zero blank flash) and live interactive TextureView attachment
 * takes ~2-4ms (zero shader compilation or mesh GC stutter).
 */
object Drawer3dEngine {

    private val _snapshotFlow = MutableStateFlow<Drawer3dSnapshot?>(null)
    val snapshotFlow: StateFlow<Drawer3dSnapshot?> = _snapshotFlow

    private val engineLock = Object()
    @Volatile
    private var workerThread: EngineThread? = null
    @Volatile
    private var eglPermanentlyUnavailable = false

    internal fun markEglUnavailable() {
        eglPermanentlyUnavailable = true
    }

    private fun ensureStarted(): EngineThread? {
        if (eglPermanentlyUnavailable) return null
        workerThread?.let { if (it.isAlive) return it }
        synchronized(engineLock) {
            if (eglPermanentlyUnavailable) return null
            workerThread?.let { if (it.isAlive) return it }
            val thread = EngineThread { snapshot ->
                _snapshotFlow.value = snapshot
            }
            workerThread = thread
            thread.start()
            return thread
        }
    }

    fun prewarm(palette: Drawer3dPalette) {
        try {
            ensureStarted()?.requestPrewarm(palette)
        } catch (_: Throwable) {
            // EGL unavailable (e.g. headless unit test or unsupported GPU context)
        }
    }

    fun attachSurface(
        surface: SurfaceTexture,
        width: Int,
        height: Int,
        yawDeg: Float,
        badgeSpinDeg: Float = 0f,
        clockHourCwDeg: Float = Drawer3dTextureView.currentDeviceTimeAngles().first,
        clockMinuteCwDeg: Float = Drawer3dTextureView.currentDeviceTimeAngles().second,
        palette: Drawer3dPalette?,
        onFirstFrameSwapped: (() -> Unit)? = null
    ) {
        try {
            ensureStarted()?.attachSurface(
                surface, width, height, yawDeg, badgeSpinDeg, clockHourCwDeg, clockMinuteCwDeg, palette, onFirstFrameSwapped
            )
        } catch (_: Throwable) {}
    }

    fun updateYaw(surface: SurfaceTexture, yawDeg: Float) {
        workerThread?.updateYaw(surface, yawDeg)
    }

    fun updateAnimations(
        surface: SurfaceTexture,
        badgeSpinDeg: Float,
        clockHourCwDeg: Float,
        clockMinuteCwDeg: Float
    ) {
        workerThread?.updateAnimations(surface, badgeSpinDeg, clockHourCwDeg, clockMinuteCwDeg)
    }

    fun updatePalette(surface: SurfaceTexture, palette: Drawer3dPalette) {
        workerThread?.updatePalette(surface, palette)
    }

    fun resizeSurface(surface: SurfaceTexture, width: Int, height: Int) {
        workerThread?.resizeSurface(surface, width, height)
    }

    fun detachSurface(surface: SurfaceTexture, releaseWhenDone: Boolean) {
        workerThread?.detachSurface(surface, releaseWhenDone)
    }
}

/**
 * Single persistent background EGL / OpenGL ES 2.0 worker thread owned by [Drawer3dEngine].
 * Sleeps via Object.wait() (0% CPU) when idle; holds no Activity/Context/View references.
 */
private class EngineThread(
    private val onSnapshotReady: (Drawer3dSnapshot) -> Unit
) : Thread("Drawer3dEngineThread") {

    private val lock = Object()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var activeSurface: SurfaceTexture? = null
    private var pendingSurface: SurfaceTexture? = null
    private var surfaceChanged = false
    private val surfacesToRelease = ArrayList<SurfaceTexture>(4)
    private var pendingFirstFrameCallback: (() -> Unit)? = null

    private var dirty = false
    private var sizeDirty = true
    private var viewportW = 1
    private var viewportH = 1
    private var yawDeg = 0f
    private var badgeSpinDeg = 0f
    private var clockHourCwDeg = 0f
    private var clockMinuteCwDeg = 0f
    private var palette: Drawer3dPalette? = null

    private var prewarmPalette: Drawer3dPalette? = null
    private var lastSnapshotPalette: Drawer3dPalette? = null
    private var snapshotRequested = false

    // EGL handles (EGLDisplay & EGLContext stay warm across bottom-sheet opens; never calls eglTerminate on shared display)
    private var egl: EGL10? = null
    private var eglDisplay: EGLDisplay = EGL10.EGL_NO_DISPLAY
    private var eglConfig: EGLConfig? = null
    private var eglContext: EGLContext = EGL10.EGL_NO_CONTEXT
    private var dummyPbufferSurface: EGLSurface = EGL10.EGL_NO_SURFACE
    private var windowSurface: EGLSurface = EGL10.EGL_NO_SURFACE
    private var supportsPbuffer = false
    private var msaaSamples = 0
    private var eglInitialized = false
    private var glResourcesInitialized = false

    // Shaders
    private var pbrProgram = 0
    private var shadowProgram = 0
    private var maskProgram = 0

    // PBR shader locations
    private var pbrAPos = -1
    private var pbrANormal = -1
    private var pbrAUv = -1
    private var pbrUMvp = -1
    private var pbrUModel = -1
    private var pbrUCameraPos = -1
    private var pbrUBaseColor = -1
    private var pbrUHighlightColor = -1
    private var pbrUShadowColor = -1
    private var pbrURoughness = -1
    private var pbrURimStrength = -1
    private var pbrUDarkMode = -1
    private var pbrUUseTex = -1
    private var pbrUTex = -1
    private var pbrUTexSpinCos = -1
    private var pbrUTexSpinSin = -1
    private var pbrUExactColorMode = -1
    private var pbrUClockDialRadius = -1
    private var pbrUEnableGrooves = -1
    private var pbrUGrooveY1 = -1
    private var pbrUGrooveY2 = -1
    private var pbrUGrooveHalfLen = -1
    private var pbrUGrooveRadius = -1
    private var pbrUFrontZ = -1
    private var pbrUGrooveColor = -1
    private var pbrUEnableKnobAo = -1
    private var pbrUKnobY0 = -1
    private var pbrUKnobY1 = -1
    private var pbrUKnobY2 = -1
    private var pbrUKnobAoRadius = -1
    private var pbrUEnableClockAo = -1
    private var pbrUClockAoPos = -1
    private var pbrUClockAoRadius = -1

    // Shadow shader locations
    private var shAPos = -1
    private var shAUv = -1
    private var shUMvp = -1
    private var shUPeakAlpha = -1
    private var shUShadowRgb = -1

    // Under-stand depth mask shader locations
    private var mkAPos = -1
    private var mkUMvp = -1

    // Procedural 3D meshes (built & uploaded to GPU ONCE for the process lifetime)
    private var dresserMesh: GpuMesh? = null
    private var knobSphereMesh: GpuMesh? = null
    private var knobStemMesh: GpuMesh? = null
    private var clockCasingMesh: GpuMesh? = null
    private var clockDialMesh: GpuMesh? = null
    private var clockHourHandMesh: GpuMesh? = null
    private var clockMinuteHandMesh: GpuMesh? = null
    private var clockPivotMesh: GpuMesh? = null
    private var clockNeckMesh: GpuMesh? = null
    private var clockTopBtnMesh: GpuMesh? = null
    private var clockSideBtnMesh: GpuMesh? = null
    private var badge1Mesh: GpuMesh? = null
    private var badge2Mesh: GpuMesh? = null
    private var badge3Mesh: GpuMesh? = null
    private var floorShadowMesh: GpuMesh? = null
    private var underStandMaskMesh: GpuMesh? = null

    // Procedural CanvasTextures (256x256 mipmapped RGBA) cached by (badgeIconArgb, isDark)
    private var texBadgeKey = 0
    private var texBadgeFolder = 0
    private var texBadgeTools = 0
    private var uploadedBadgeIconArgb: Int? = null
    private var uploadedBadgeIsDark: Boolean? = null

    // Pre-allocated scratch matrices (zero per-frame allocations)
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val rootModelMatrix = FloatArray(16)
    private val partModelMatrix = FloatArray(16)
    private val handModelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    init {
        isDaemon = true
        priority = Thread.NORM_PRIORITY - 1
    }

    fun requestPrewarm(pal: Drawer3dPalette) {
        synchronized(lock) {
            prewarmPalette = pal
            if (palette == null) palette = pal
            if (lastSnapshotPalette != pal) {
                snapshotRequested = true
                lock.notifyAll()
            }
        }
    }

    fun attachSurface(
        surface: SurfaceTexture,
        width: Int,
        height: Int,
        initialYawDeg: Float,
        initialBadgeSpinDeg: Float,
        initialClockHourCwDeg: Float,
        initialClockMinuteCwDeg: Float,
        initialPalette: Drawer3dPalette?,
        onFirstFrameSwapped: (() -> Unit)?
    ) {
        synchronized(lock) {
            pendingSurface = surface
            surfaceChanged = true
            viewportW = max(1, width)
            viewportH = max(1, height)
            sizeDirty = true
            yawDeg = initialYawDeg
            badgeSpinDeg = initialBadgeSpinDeg
            clockHourCwDeg = initialClockHourCwDeg
            clockMinuteCwDeg = initialClockMinuteCwDeg
            if (initialPalette != null) {
                palette = initialPalette
                prewarmPalette = initialPalette
            }
            pendingFirstFrameCallback = onFirstFrameSwapped
            dirty = true
            priority = Thread.NORM_PRIORITY + 1
            lock.notifyAll()
        }
    }

    fun updateYaw(surface: SurfaceTexture, newYawDeg: Float) {
        synchronized(lock) {
            if (activeSurface !== surface && pendingSurface !== surface) return
            yawDeg = newYawDeg
            dirty = true
            lock.notifyAll()
        }
    }

    fun updateAnimations(
        surface: SurfaceTexture,
        newBadgeSpinDeg: Float,
        newClockHourCwDeg: Float,
        newClockMinuteCwDeg: Float
    ) {
        synchronized(lock) {
            if (activeSurface !== surface && pendingSurface !== surface) return
            badgeSpinDeg = newBadgeSpinDeg
            clockHourCwDeg = newClockHourCwDeg
            clockMinuteCwDeg = newClockMinuteCwDeg
            dirty = true
            lock.notifyAll()
        }
    }

    fun updatePalette(surface: SurfaceTexture, newPalette: Drawer3dPalette) {
        synchronized(lock) {
            if (activeSurface !== surface && pendingSurface !== surface) return
            palette = newPalette
            prewarmPalette = newPalette
            if (lastSnapshotPalette != newPalette) {
                snapshotRequested = true
            }
            dirty = true
            lock.notifyAll()
        }
    }

    fun resizeSurface(surface: SurfaceTexture, w: Int, h: Int) {
        synchronized(lock) {
            if (activeSurface !== surface && pendingSurface !== surface) return
            viewportW = max(1, w)
            viewportH = max(1, h)
            sizeDirty = true
            dirty = true
            lock.notifyAll()
        }
    }

    fun detachSurface(surface: SurfaceTexture, releaseWhenDone: Boolean) {
        synchronized(lock) {
            if (pendingSurface === surface) {
                pendingSurface = null
                surfaceChanged = true
                pendingFirstFrameCallback = null
            } else if (activeSurface === surface) {
                surfaceChanged = true
                if (pendingSurface == null) {
                    pendingFirstFrameCallback = null
                }
            }
            if (releaseWhenDone && !surfacesToRelease.contains(surface)) {
                surfacesToRelease.add(surface)
            }
            lock.notifyAll()
        }
    }

    override fun run() {
        try {
            while (true) {
                var doSurfaceChange: Boolean
                var targetSurface: SurfaceTexture?
                var releaseList: Array<SurfaceTexture>?
                var doRenderLive: Boolean
                var localYaw: Float
                var localSpinDeg: Float
                var localHourCwDeg: Float
                var localMinuteCwDeg: Float
                var localPalette: Drawer3dPalette?
                var needSize: Boolean
                var localW: Int
                var localH: Int
                var firstFrameCb: (() -> Unit)?
                var doSnapshot: Boolean
                var snapPal: Drawer3dPalette?

                synchronized(lock) {
                    while (true) {
                        val hasWork = surfaceChanged ||
                            surfacesToRelease.isNotEmpty() ||
                            (windowSurface != EGL10.EGL_NO_SURFACE && dirty && palette != null) ||
                            (!eglInitialized && (prewarmPalette != null || pendingSurface != null)) ||
                            (windowSurface == EGL10.EGL_NO_SURFACE && !surfaceChanged && snapshotRequested && prewarmPalette != null)

                        if (hasWork) break
                        try {
                            priority = Thread.NORM_PRIORITY - 1
                            lock.wait()
                        } catch (_: InterruptedException) {
                            return
                        }
                    }

                    doSurfaceChange = surfaceChanged
                    targetSurface = pendingSurface
                    surfaceChanged = false

                    releaseList = if (surfacesToRelease.isNotEmpty()) {
                        val arr = surfacesToRelease.toTypedArray()
                        surfacesToRelease.clear()
                        arr
                    } else {
                        null
                    }

                    localYaw = yawDeg
                    localSpinDeg = badgeSpinDeg
                    localHourCwDeg = clockHourCwDeg
                    localMinuteCwDeg = clockMinuteCwDeg
                    localPalette = palette ?: prewarmPalette
                    needSize = sizeDirty
                    localW = viewportW
                    localH = viewportH

                    doRenderLive = dirty && localPalette != null
                    if (doRenderLive && !doSurfaceChange && windowSurface != EGL10.EGL_NO_SURFACE) {
                        dirty = false
                        sizeDirty = false
                    }
                    firstFrameCb = pendingFirstFrameCallback

                    doSnapshot = !doSurfaceChange &&
                        windowSurface == EGL10.EGL_NO_SURFACE &&
                        snapshotRequested &&
                        prewarmPalette != null
                    snapPal = prewarmPalette
                    if (doSnapshot) {
                        snapshotRequested = false
                    }
                }

                // 1. Lazy one-time EGL + GL resource warmup
                if (!eglInitialized) {
                    if (!initEglOnce()) {
                        Drawer3dEngine.markEglUnavailable()
                        releaseList?.forEach { safeReleaseSurfaceTexture(it) }
                        return
                    }
                }

                // 2. Attach / detach TextureView window surface
                if (doSurfaceChange) {
                    switchWindowSurface(targetSurface)
                    releaseList?.forEach { safeReleaseSurfaceTexture(it) }
                    // Immediately consume dirty state for first frame on newly attached surface
                    val palNow: Drawer3dPalette?
                    val yawNow: Float
                    val spinNow: Float
                    val hourNow: Float
                    val minNow: Float
                    val wNow: Int
                    val hNow: Int
                    val cbNow: (() -> Unit)?
                    synchronized(lock) {
                        palNow = palette ?: prewarmPalette
                        yawNow = yawDeg
                        spinNow = badgeSpinDeg
                        hourNow = clockHourCwDeg
                        minNow = clockMinuteCwDeg
                        wNow = viewportW
                        hNow = viewportH
                        cbNow = pendingFirstFrameCallback
                        if (windowSurface != EGL10.EGL_NO_SURFACE && palNow != null) {
                            dirty = false
                            sizeDirty = false
                            pendingFirstFrameCallback = null
                        }
                    }
                    if (windowSurface != EGL10.EGL_NO_SURFACE && palNow != null) {
                        if (!glResourcesInitialized) initGlResourcesOnce()
                        renderLiveFrame(wNow, hNow, true, yawNow, spinNow, hourNow, minNow, palNow)
                        cbNow?.let { cb -> mainHandler.post(cb) }
                    }
                    continue
                }

                // Release any orphaned surfaces even if surfaceChanged was already handled
                releaseList?.forEach { safeReleaseSurfaceTexture(it) }

                // 3. Render live interactive 3D frame on attached TextureView
                if (windowSurface != EGL10.EGL_NO_SURFACE && doRenderLive && localPalette != null) {
                    if (!glResourcesInitialized) initGlResourcesOnce()
                    renderLiveFrame(localW, localH, needSize, localYaw, localSpinDeg, localHourCwDeg, localMinuteCwDeg, localPalette)
                    if (firstFrameCb != null) {
                        synchronized(lock) {
                            if (pendingFirstFrameCallback === firstFrameCb) {
                                pendingFirstFrameCallback = null
                            }
                        }
                        mainHandler.post(firstFrameCb)
                    }
                    continue
                }

                // 4. Offscreen 0-degree pre-warm snapshot when idle (keeps Frame 0 instant!)
                if (doSnapshot && snapPal != null && supportsPbuffer) {
                    if (!glResourcesInitialized && dummyPbufferSurface != EGL10.EGL_NO_SURFACE) {
                        egl?.eglMakeCurrent(eglDisplay, dummyPbufferSurface, dummyPbufferSurface, eglContext)
                        initGlResourcesOnce()
                    }
                    if (glResourcesInitialized) {
                        renderOffscreenSnapshot(snapPal)
                    }
                }
            }
        } catch (_: Throwable) {
            Drawer3dEngine.markEglUnavailable()
        }
    }

    private fun safeReleaseSurfaceTexture(st: SurfaceTexture) {
        try {
            st.release()
        } catch (_: Throwable) {
        }
    }

    private fun switchWindowSurface(targetSurface: SurfaceTexture?) {
        val egl10 = egl ?: return
        // Detach and destroy old window surface cleanly before releasing its SurfaceTexture
        if (windowSurface != EGL10.EGL_NO_SURFACE) {
            if (dummyPbufferSurface != EGL10.EGL_NO_SURFACE) {
                egl10.eglMakeCurrent(eglDisplay, dummyPbufferSurface, dummyPbufferSurface, eglContext)
            } else {
                egl10.eglMakeCurrent(eglDisplay, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT)
            }
            egl10.eglDestroySurface(eglDisplay, windowSurface)
            windowSurface = EGL10.EGL_NO_SURFACE
        }

        synchronized(lock) {
            activeSurface = null
        }

        if (targetSurface != null && eglConfig != null) {
            val newSurf = try {
                egl10.eglCreateWindowSurface(eglDisplay, eglConfig, targetSurface, null)
            } catch (_: Throwable) {
                EGL10.EGL_NO_SURFACE
            }
            if (newSurf != null && newSurf != EGL10.EGL_NO_SURFACE) {
                if (egl10.eglMakeCurrent(eglDisplay, newSurf, newSurf, eglContext)) {
                    windowSurface = newSurf
                    synchronized(lock) {
                        activeSurface = targetSurface
                    }
                } else {
                    egl10.eglDestroySurface(eglDisplay, newSurf)
                }
            }
        }
    }

    private fun renderLiveFrame(
        w: Int,
        h: Int,
        updateViewport: Boolean,
        yaw: Float,
        spinDeg: Float,
        hourCwDeg: Float,
        minuteCwDeg: Float,
        pal: Drawer3dPalette
    ) {
        val egl10 = egl ?: return
        if (windowSurface == EGL10.EGL_NO_SURFACE) return
        if (updateViewport) {
            GLES20.glViewport(0, 0, w, h)
            val aspect = w.toFloat() / max(1, h).toFloat()
            Matrix.perspectiveM(projMatrix, 0, SceneDims.FOV_Y, aspect, 1.0f, 35.0f)
        }
        ensureCanvasTextures(pal)
        renderFrame(yaw, spinDeg, hourCwDeg, minuteCwDeg, pal)
        egl10.eglSwapBuffers(eglDisplay, windowSurface)
    }

    private fun renderOffscreenSnapshot(pal: Drawer3dPalette) {
        val egl10 = egl ?: return
        val cfg = eglConfig ?: return
        if (!supportsPbuffer) return

        // Exact 250:180 aspect ratio matching UtilityDrawerHeroBadge (supersampled if non-MSAA)
        val snapW = if (msaaSamples >= 2) 500 else 625
        val snapH = if (msaaSamples >= 2) 360 else 450

        val pbAttribs = intArrayOf(
            EGL10.EGL_WIDTH, snapW,
            EGL10.EGL_HEIGHT, snapH,
            EGL10.EGL_NONE
        )
        val snapSurface = try {
            egl10.eglCreatePbufferSurface(eglDisplay, cfg, pbAttribs)
        } catch (_: Throwable) {
            EGL10.EGL_NO_SURFACE
        }
        if (snapSurface == null || snapSurface == EGL10.EGL_NO_SURFACE) return

        try {
            if (!egl10.eglMakeCurrent(eglDisplay, snapSurface, snapSurface, eglContext)) return
            if (!glResourcesInitialized) initGlResourcesOnce()

            GLES20.glViewport(0, 0, snapW, snapH)
            val aspect = snapW.toFloat() / snapH.toFloat()
            Matrix.perspectiveM(projMatrix, 0, SceneDims.FOV_Y, aspect, 1.0f, 35.0f)

            ensureCanvasTextures(pal)
            val (snapHourCw, snapMinuteCw) = Drawer3dTextureView.currentDeviceTimeAngles()
            renderFrame(
                yaw = 0f,
                badgeSpinDeg = 0f,
                clockHourCwDeg = snapHourCw,
                clockMinuteCwDeg = snapMinuteCw,
                pal = pal
            )
            GLES20.glFinish()

            val rowBytes = snapW * 4
            val totalBytes = rowBytes * snapH
            val rawBuf = ByteBuffer.allocateDirect(totalBytes).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, snapW, snapH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, rawBuf)

            val rawArr = ByteArray(totalBytes)
            rawBuf.position(0)
            rawBuf.get(rawArr)

            // Vertically flip OpenGL bottom-up rows into Android top-down premultiplied ARGB_8888 Bitmap
            val flippedArr = ByteArray(totalBytes)
            for (y in 0 until snapH) {
                System.arraycopy(rawArr, (snapH - 1 - y) * rowBytes, flippedArr, y * rowBytes, rowBytes)
            }
            val bmp = Bitmap.createBitmap(snapW, snapH, Bitmap.Config.ARGB_8888)
            bmp.copyPixelsFromBuffer(ByteBuffer.wrap(flippedArr))

            synchronized(lock) {
                lastSnapshotPalette = pal
            }
            onSnapshotReady(Drawer3dSnapshot(pal, bmp.asImageBitmap()))
        } catch (_: Throwable) {
            // Non-fatal: live TextureView will still render seamlessly
        } finally {
            if (dummyPbufferSurface != EGL10.EGL_NO_SURFACE) {
                egl10.eglMakeCurrent(eglDisplay, dummyPbufferSurface, dummyPbufferSurface, eglContext)
            } else {
                egl10.eglMakeCurrent(eglDisplay, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT)
            }
            egl10.eglDestroySurface(eglDisplay, snapSurface)
        }
    }

    private fun initEglOnce(): Boolean {
        val egl10 = EGLContext.getEGL() as? EGL10 ?: return false
        egl = egl10
        eglDisplay = egl10.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY)
        if (eglDisplay == EGL10.EGL_NO_DISPLAY) return false

        val version = IntArray(2)
        if (!egl10.eglInitialize(eglDisplay, version)) return false

        // Prefer combined WINDOW + PBUFFER config with 4x MSAA -> 2x MSAA -> 0x MSAA -> WINDOW-only fallback
        var cfg: EGLConfig? = null
        val pbufferWindowMask = EGL10.EGL_WINDOW_BIT or EGL10.EGL_PBUFFER_BIT
        cfg = chooseBestConfig(egl10, 4, pbufferWindowMask)?.also {
            supportsPbuffer = true; msaaSamples = 4
        }
        if (cfg == null) {
            cfg = chooseBestConfig(egl10, 2, pbufferWindowMask)?.also {
                supportsPbuffer = true; msaaSamples = 2
            }
        }
        if (cfg == null) {
            cfg = chooseBestConfig(egl10, 0, pbufferWindowMask)?.also {
                supportsPbuffer = true; msaaSamples = 0
            }
        }
        if (cfg == null) {
            cfg = chooseBestConfig(egl10, 4, EGL10.EGL_WINDOW_BIT)?.also {
                supportsPbuffer = false; msaaSamples = 4
            }
        }
        if (cfg == null) {
            cfg = chooseBestConfig(egl10, 0, EGL10.EGL_WINDOW_BIT)?.also {
                supportsPbuffer = false; msaaSamples = 0
            }
        }
        if (cfg == null) return false
        eglConfig = cfg

        val ctxAttribs = intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 2, EGL10.EGL_NONE)
        eglContext = egl10.eglCreateContext(eglDisplay, cfg, EGL10.EGL_NO_CONTEXT, ctxAttribs)
        if (eglContext == EGL10.EGL_NO_CONTEXT) return false

        if (supportsPbuffer) {
            val pbAttribs = intArrayOf(EGL10.EGL_WIDTH, 1, EGL10.EGL_HEIGHT, 1, EGL10.EGL_NONE)
            dummyPbufferSurface = egl10.eglCreatePbufferSurface(eglDisplay, cfg, pbAttribs)
            if (dummyPbufferSurface != EGL10.EGL_NO_SURFACE) {
                if (egl10.eglMakeCurrent(eglDisplay, dummyPbufferSurface, dummyPbufferSurface, eglContext)) {
                    initGlResourcesOnce()
                }
            } else {
                dummyPbufferSurface = EGL10.EGL_NO_SURFACE
                supportsPbuffer = false
            }
        }

        eglInitialized = true
        return true
    }

    private fun chooseBestConfig(egl10: EGL10, samples: Int, surfaceTypeMask: Int): EGLConfig? {
        val attribs = if (samples > 0) {
            intArrayOf(
                EGL10.EGL_SURFACE_TYPE, surfaceTypeMask,
                EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 16,
                EGL10.EGL_SAMPLE_BUFFERS, 1,
                EGL10.EGL_SAMPLES, samples,
                EGL10.EGL_NONE
            )
        } else {
            intArrayOf(
                EGL10.EGL_SURFACE_TYPE, surfaceTypeMask,
                EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 16,
                EGL10.EGL_NONE
            )
        }
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (egl10.eglChooseConfig(eglDisplay, attribs, configs, 1, numConfigs) && numConfigs[0] > 0) {
            return configs[0]
        }
        return null
    }

    private fun initGlResourcesOnce() {
        if (glResourcesInitialized) return
        glResourcesInitialized = true
        pbrProgram = createProgram(PBR_VERTEX_SHADER, PBR_FRAGMENT_SHADER)
        shadowProgram = createProgram(SHADOW_VERTEX_SHADER, SHADOW_FRAGMENT_SHADER)
        maskProgram = createProgram(MASK_VERTEX_SHADER, MASK_FRAGMENT_SHADER)

        pbrAPos = GLES20.glGetAttribLocation(pbrProgram, "aPos")
        pbrANormal = GLES20.glGetAttribLocation(pbrProgram, "aNormal")
        pbrAUv = GLES20.glGetAttribLocation(pbrProgram, "aUv")
        pbrUMvp = GLES20.glGetUniformLocation(pbrProgram, "uMvp")
        pbrUModel = GLES20.glGetUniformLocation(pbrProgram, "uModel")
        pbrUCameraPos = GLES20.glGetUniformLocation(pbrProgram, "uCameraPos")
        pbrUBaseColor = GLES20.glGetUniformLocation(pbrProgram, "uBaseColor")
        pbrUHighlightColor = GLES20.glGetUniformLocation(pbrProgram, "uHighlightColor")
        pbrUShadowColor = GLES20.glGetUniformLocation(pbrProgram, "uShadowColor")
        pbrURoughness = GLES20.glGetUniformLocation(pbrProgram, "uRoughness")
        pbrURimStrength = GLES20.glGetUniformLocation(pbrProgram, "uRimStrength")
        pbrUDarkMode = GLES20.glGetUniformLocation(pbrProgram, "uDarkMode")
        pbrUUseTex = GLES20.glGetUniformLocation(pbrProgram, "uUseTex")
        pbrUTex = GLES20.glGetUniformLocation(pbrProgram, "uTex")
        pbrUTexSpinCos = GLES20.glGetUniformLocation(pbrProgram, "uTexSpinCos")
        pbrUTexSpinSin = GLES20.glGetUniformLocation(pbrProgram, "uTexSpinSin")
        pbrUExactColorMode = GLES20.glGetUniformLocation(pbrProgram, "uExactColorMode")
        pbrUClockDialRadius = GLES20.glGetUniformLocation(pbrProgram, "uClockDialRadius")
        pbrUEnableGrooves = GLES20.glGetUniformLocation(pbrProgram, "uEnableGrooves")
        pbrUGrooveY1 = GLES20.glGetUniformLocation(pbrProgram, "uGrooveY1")
        pbrUGrooveY2 = GLES20.glGetUniformLocation(pbrProgram, "uGrooveY2")
        pbrUGrooveHalfLen = GLES20.glGetUniformLocation(pbrProgram, "uGrooveHalfLen")
        pbrUGrooveRadius = GLES20.glGetUniformLocation(pbrProgram, "uGrooveRadius")
        pbrUFrontZ = GLES20.glGetUniformLocation(pbrProgram, "uFrontZ")
        pbrUGrooveColor = GLES20.glGetUniformLocation(pbrProgram, "uGrooveColor")
        pbrUEnableKnobAo = GLES20.glGetUniformLocation(pbrProgram, "uEnableKnobAo")
        pbrUKnobY0 = GLES20.glGetUniformLocation(pbrProgram, "uKnobY0")
        pbrUKnobY1 = GLES20.glGetUniformLocation(pbrProgram, "uKnobY1")
        pbrUKnobY2 = GLES20.glGetUniformLocation(pbrProgram, "uKnobY2")
        pbrUKnobAoRadius = GLES20.glGetUniformLocation(pbrProgram, "uKnobAoRadius")
        pbrUEnableClockAo = GLES20.glGetUniformLocation(pbrProgram, "uEnableClockAo")
        pbrUClockAoPos = GLES20.glGetUniformLocation(pbrProgram, "uClockAoPos")
        pbrUClockAoRadius = GLES20.glGetUniformLocation(pbrProgram, "uClockAoRadius")

        shAPos = GLES20.glGetAttribLocation(shadowProgram, "aPos")
        shAUv = GLES20.glGetAttribLocation(shadowProgram, "aUv")
        shUMvp = GLES20.glGetUniformLocation(shadowProgram, "uMvp")
        shUPeakAlpha = GLES20.glGetUniformLocation(shadowProgram, "uPeakAlpha")
        shUShadowRgb = GLES20.glGetUniformLocation(shadowProgram, "uShadowRgb")

        mkAPos = GLES20.glGetAttribLocation(maskProgram, "aPos")
        mkUMvp = GLES20.glGetUniformLocation(maskProgram, "uMvp")

        // Build all composite procedural 3D meshes once
        dresserMesh = GpuMesh(Drawer3dGeometryBuilder.buildBeveledDresser())
        knobSphereMesh = GpuMesh(Drawer3dGeometryBuilder.buildUvSphere(SceneDims.KNOB_RADIUS, 24, 16))
        knobStemMesh = GpuMesh(Drawer3dGeometryBuilder.buildCylinderZ(SceneDims.KNOB_RADIUS * 0.56f, 0.08f, 16))

        // True 100% 3D-modeled Stopwatch (hollow recessed 3D bezel casing, recessed 3D dial floor,
        // 3D beveled capsule hour & minute hands, 3D dome center pivot, 3D neck & pushers)
        val rClock = SceneDims.CLOCK_R
        val rDial = SceneDims.CLOCK_DIAL_R
        val halfClockD = SceneDims.CLOCK_DEPTH * 0.5f
        val dialFloorZ = halfClockD - SceneDims.CLOCK_RECESS_DEPTH
        val handTailBack = rDial * 0.094f

        clockCasingMesh = GpuMesh(
            Drawer3dGeometryBuilder.buildRecessedStopwatchCasing(
                outerR = rClock,
                innerR = rDial,
                depth = SceneDims.CLOCK_DEPTH,
                recessDepth = SceneDims.CLOCK_RECESS_DEPTH,
                outerBevel = 0.022f,
                innerBevel = 0.012f,
                segs = 64
            )
        )
        clockDialMesh = GpuMesh(
            Drawer3dGeometryBuilder.buildRecessedDialDisc(
                radius = rDial + 0.005f,
                zBase = dialFloorZ,
                domeHeight = 0.005f,
                segs = 64
            )
        )
        // Hour hand built pointing to 12 o'clock (90° in OpenGL +Y up) and rotated dynamically clockwise
        clockHourHandMesh = GpuMesh(
            Drawer3dGeometryBuilder.build3dClockHand(
                angleDeg = 90f,
                startDist = -handTailBack,
                endDist = rDial * 0.52f,
                halfWidth = rDial * 0.10f,
                zBase = dialFloorZ + 0.003f,
                height = 0.020f,
                bevelR = 0.007f
            )
        )
        // Minute hand built pointing to 12 o'clock (90° in OpenGL +Y up) and rotated dynamically clockwise
        clockMinuteHandMesh = GpuMesh(
            Drawer3dGeometryBuilder.build3dClockHand(
                angleDeg = 90f,
                startDist = -handTailBack,
                endDist = rDial * 0.72f,
                halfWidth = rDial * 0.075f,
                zBase = dialFloorZ + 0.003f,
                height = 0.024f,
                bevelR = 0.007f
            )
        )
        // 3D Center Pivot Dome (exact radius = hourStroke * 0.70 = 0.14 * rDial)
        clockPivotMesh = GpuMesh(
            Drawer3dGeometryBuilder.build3dPivotDome(
                radius = rDial * 0.14f,
                zBase = dialFloorZ + 0.004f,
                height = 0.028f,
                slices = 28,
                stacks = 10
            )
        )
        clockNeckMesh = GpuMesh(Drawer3dGeometryBuilder.buildCylinderY(rClock * 0.18f, rClock * 0.18f, 18))
        clockTopBtnMesh = GpuMesh(Drawer3dGeometryBuilder.buildHorizontalCapsule(rClock * 0.41f, rClock * 0.17f, 18))
        clockSideBtnMesh = GpuMesh(
            Drawer3dGeometryBuilder.buildBeveledRoundedTab(
                halfW = rClock * 0.19f,
                halfH = rClock * 0.185f,
                halfD = SceneDims.CLOCK_DEPTH * 0.30f,
                cornerR = rClock * 0.11f,
                bevelR = 0.016f
            )
        )

        badge1Mesh = GpuMesh(Drawer3dGeometryBuilder.buildBeveledStarBadge(
            halfDepth = SceneDims.BADGE_HALF_D,
            bevelR = 0.046f,
            uvRadius = SceneDims.BADGE1_R,
            samples = 112
        ) { theta ->
            SceneDims.BADGE1_R * (0.84f + 0.16f * cos(4f * theta - (PI / 4f).toFloat()))
        })
        badge2Mesh = GpuMesh(Drawer3dGeometryBuilder.buildBeveledStarBadge(
            halfDepth = SceneDims.BADGE_HALF_D,
            bevelR = 0.046f,
            uvRadius = SceneDims.BADGE_SCALLOP_MAX,
            samples = 128
        ) { theta ->
            val rAvg = (SceneDims.BADGE_SCALLOP_MAX + SceneDims.BADGE_SCALLOP_MIN) * 0.5f
            val rAmp = (SceneDims.BADGE_SCALLOP_MAX - SceneDims.BADGE_SCALLOP_MIN) * 0.5f
            rAvg + rAmp * cos(8f * theta)
        })
        badge3Mesh = GpuMesh(Drawer3dGeometryBuilder.buildBeveledStarBadge(
            halfDepth = SceneDims.BADGE_HALF_D,
            bevelR = 0.046f,
            uvRadius = SceneDims.BADGE_SCALLOP_MAX,
            samples = 128
        ) { theta ->
            val rAvg = (SceneDims.BADGE_SCALLOP_MAX + SceneDims.BADGE_SCALLOP_MIN) * 0.5f
            val rAmp = (SceneDims.BADGE_SCALLOP_MAX - SceneDims.BADGE_SCALLOP_MIN) * 0.5f
            rAvg + rAmp * cos(8f * theta + (PI / 8f).toFloat())
        })

        floorShadowMesh = GpuMesh(Drawer3dGeometryBuilder.buildBackCastShadowQuad())
        underStandMaskMesh = GpuMesh(Drawer3dGeometryBuilder.buildUnderStandExclusionCurtain())

        val texIds = IntArray(3)
        GLES20.glGenTextures(3, texIds, 0)
        texBadgeKey = texIds[0]
        texBadgeFolder = texIds[1]
        texBadgeTools = texIds[2]

        Matrix.setLookAtM(
            viewMatrix, 0,
            0f, SceneDims.CAM_LOOK_Y, SceneDims.CAM_DIST,
            0f, SceneDims.CAM_LOOK_Y, 0f,
            0f, 1f, 0f
        )
    }

    private fun ensureCanvasTextures(pal: Drawer3dPalette) {
        val iconArgb = pal.badgeIconColor.toArgb()
        if (uploadedBadgeIconArgb == iconArgb && uploadedBadgeIsDark == pal.isDark) return
        uploadBitmapTexture(texBadgeKey, Drawer3dTextureFactory.createKeyIconBitmap(pal))
        uploadBitmapTexture(texBadgeFolder, Drawer3dTextureFactory.createFolderIconBitmap(pal))
        uploadBitmapTexture(texBadgeTools, Drawer3dTextureFactory.createToolsIconBitmap(pal))
        uploadedBadgeIconArgb = iconArgb
        uploadedBadgeIsDark = pal.isDark
    }

    private fun uploadBitmapTexture(texId: Int, bitmap: Bitmap) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        bitmap.recycle()
    }

    private fun renderFrame(
        yaw: Float,
        badgeSpinDeg: Float,
        clockHourCwDeg: Float,
        clockMinuteCwDeg: Float,
        pal: Drawer3dPalette
    ) {
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glColorMask(true, true, true, true)
        GLES20.glDepthMask(true)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)

        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        val absYawFrac = (abs(yaw) / 42f).coerceIn(0f, 1.15f)
        val pitchDeg = absYawFrac * 10.5f

        // Root cabinet transform: rotate yaw around +Y, then tilt slightly forward around +X so top & shadow show naturally
        Matrix.setIdentityM(rootModelMatrix, 0)
        Matrix.rotateM(rootModelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(rootModelMatrix, 0, yaw, 0f, 1f, 0f)

        // =========================================================================
        // PASS 1: Invisible Depth-Only Under-Stand Mask
        // Writes depth across the front stand arch & below-stand space so ZERO
        // shadow pixels can ever appear underneath the drawer stand or bottom arch!
        // =========================================================================
        GLES20.glColorMask(false, false, false, false)
        GLES20.glDepthMask(true)
        GLES20.glUseProgram(maskProgram)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, rootModelMatrix, 0)
        GLES20.glUniformMatrix4fv(mkUMvp, 1, false, mvpMatrix, 0)
        underStandMaskMesh?.draw(mkAPos, -1, -1)

        // =========================================================================
        // PASS 2: Physically Grounded Two-Layer Back-Cast Studio Shadow (strictly z <= -halfD)
        // =========================================================================
        GLES20.glColorMask(true, true, true, true)
        GLES20.glDepthMask(false)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glUseProgram(shadowProgram)
        GLES20.glUniformMatrix4fv(shUMvp, 1, false, mvpMatrix, 0)
        val shadowPeak = (if (pal.isDark) 0.48f else 0.27f) * (0.72f + 0.28f * absYawFrac.coerceAtMost(1f))
        GLES20.glUniform1f(shUPeakAlpha, shadowPeak)
        // Subtle warm-tinted studio shadow umbra in light mode; deep neutral umbra in dark mode
        val shadowTint = lerp(Color.Black, pal.dresserSideShadow, if (pal.isDark) 0.14f else 0.30f)
        GLES20.glUniform3f(shUShadowRgb, shadowTint.red, shadowTint.green, shadowTint.blue)
        floorShadowMesh?.draw(shAPos, -1, shAUv)

        // =========================================================================
        // PASS 3: Clear Depth Buffer Only (preserve shadow in color buffer!)
        // =========================================================================
        GLES20.glDepthMask(true)
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glDisable(GLES20.GL_BLEND)

        // =========================================================================
        // PASS 4: Hardware Depth-Tested Studio PBR 3D Models
        // =========================================================================
        GLES20.glUseProgram(pbrProgram)
        GLES20.glUniform3f(pbrUCameraPos, 0f, SceneDims.CAM_LOOK_Y, SceneDims.CAM_DIST)
        GLES20.glUniform1f(pbrUDarkMode, if (pal.isDark) 1f else 0f)
        GLES20.glUniform1i(pbrUTex, 0)

        // 4A. Main Sculpted Matte Clay 3-Drawer Cabinet (with analytical SDF carved grooves + knob & clock contact AO)
        drawPbrPart(
            mesh = dresserMesh,
            modelMatrix = rootModelMatrix,
            baseColor = pal.dresserMid,
            highlightColor = pal.dresserTopHighlight,
            shadowColor = pal.dresserSideShadow,
            roughness = 0.68f,
            rimStrength = if (pal.isDark) 0.14f else 0.10f,
            texId = 0,
            enableGrooves = true,
            grooveColor = pal.dresserGroove,
            enableKnobAo = true,
            enableClockAo = true
        )

        // 4B. Three Plump 3D Spherical Matte Clay Drawer Knobs + Stems
        val knobYs = floatArrayOf(SceneDims.KNOB_Y0, SceneDims.KNOB_Y1, SceneDims.KNOB_Y2)
        for (ky in knobYs) {
            Matrix.setIdentityM(partModelMatrix, 0)
            Matrix.translateM(partModelMatrix, 0, 0f, ky, SceneDims.HALF_D + 0.02f)
            Matrix.multiplyMM(partModelMatrix, 0, rootModelMatrix, 0, partModelMatrix, 0)
            drawPbrPart(
                mesh = knobStemMesh,
                modelMatrix = partModelMatrix,
                baseColor = pal.knobShadow,
                highlightColor = pal.knobColor,
                shadowColor = pal.knobShadow,
                roughness = 0.56f,
                rimStrength = 0.08f
            )

            Matrix.setIdentityM(partModelMatrix, 0)
            Matrix.translateM(partModelMatrix, 0, 0f, ky, SceneDims.HALF_D + SceneDims.KNOB_PROTRUSION)
            Matrix.multiplyMM(partModelMatrix, 0, rootModelMatrix, 0, partModelMatrix, 0)
            drawPbrPart(
                mesh = knobSphereMesh,
                modelMatrix = partModelMatrix,
                baseColor = pal.knobColor,
                highlightColor = pal.knobHighlight,
                shadowColor = pal.knobShadow,
                roughness = 0.46f,
                rimStrength = 0.16f
            )
        }

        // 4C. True 100% 3D-Modeled 8-Part Stopwatch Clock Always Physically Attached to Top of Cabinet
        val clockCenterY = SceneDims.CLOCK_PHYSICAL_Y
        val clockZ = SceneDims.CLOCK_Z

        GLES20.glUniform1f(pbrUClockDialRadius, SceneDims.CLOCK_DIAL_R)

        // 1) Hollow 3D Sculpted Casing & Raised 3D Bezel Ring (16% rim thickness matching Parking Timer)
        Matrix.setIdentityM(partModelMatrix, 0)
        Matrix.translateM(partModelMatrix, 0, 0f, clockCenterY, clockZ)
        Matrix.multiplyMM(partModelMatrix, 0, rootModelMatrix, 0, partModelMatrix, 0)
        drawPbrPart(
            mesh = clockCasingMesh,
            modelMatrix = partModelMatrix,
            baseColor = pal.clockCasingColor,
            highlightColor = pal.clockCasingHighlight,
            shadowColor = pal.clockCasingShadow,
            roughness = 0.62f,
            rimStrength = 0.04f,
            exactColorMode = 1f
        )

        // 2) Recessed 3D Inner Dial Floor (pure procedural exact gradient matching Parking Timer dial 1:1)
        drawPbrPart(
            mesh = clockDialMesh,
            modelMatrix = partModelMatrix,
            baseColor = pal.clockDialMid,
            highlightColor = pal.clockDialTop,
            shadowColor = pal.clockDialBottom,
            roughness = 0.65f,
            rimStrength = 0.0f,
            exactColorMode = 3f
        )

        // 3) True 3D Beveled Hour Hand, Minute Hand (animated clockwise onto live device time) & Center Pivot Dome
        val handHighlight = lerp(pal.clockHandColor, Color.White, 0.12f)
        val handShadow = lerp(pal.clockHandColor, Color.Black, 0.20f)
        Matrix.setIdentityM(handModelMatrix, 0)
        Matrix.rotateM(handModelMatrix, 0, -clockHourCwDeg, 0f, 0f, 1f)
        Matrix.multiplyMM(handModelMatrix, 0, partModelMatrix, 0, handModelMatrix, 0)
        drawPbrPart(
            mesh = clockHourHandMesh,
            modelMatrix = handModelMatrix,
            baseColor = pal.clockHandColor,
            highlightColor = handHighlight,
            shadowColor = handShadow,
            roughness = 0.52f,
            rimStrength = 0.03f,
            exactColorMode = 1f
        )
        Matrix.setIdentityM(handModelMatrix, 0)
        Matrix.rotateM(handModelMatrix, 0, -clockMinuteCwDeg, 0f, 0f, 1f)
        Matrix.multiplyMM(handModelMatrix, 0, partModelMatrix, 0, handModelMatrix, 0)
        drawPbrPart(
            mesh = clockMinuteHandMesh,
            modelMatrix = handModelMatrix,
            baseColor = pal.clockHandColor,
            highlightColor = handHighlight,
            shadowColor = handShadow,
            roughness = 0.52f,
            rimStrength = 0.03f,
            exactColorMode = 1f
        )
        drawPbrPart(
            mesh = clockPivotMesh,
            modelMatrix = partModelMatrix,
            baseColor = pal.clockHandColor,
            highlightColor = handHighlight,
            shadowColor = handShadow,
            roughness = 0.48f,
            rimStrength = 0.04f,
            exactColorMode = 1f
        )

        // 4) Top crown neck (snug against casing top, matching Parking Timer)
        Matrix.setIdentityM(partModelMatrix, 0)
        Matrix.translateM(partModelMatrix, 0, 0f, clockCenterY + SceneDims.CLOCK_R * 1.00f, clockZ)
        Matrix.multiplyMM(partModelMatrix, 0, rootModelMatrix, 0, partModelMatrix, 0)
        drawPbrPart(
            mesh = clockNeckMesh,
            modelMatrix = partModelMatrix,
            baseColor = pal.clockNeckColor,
            highlightColor = pal.clockTopBtnColor,
            shadowColor = pal.clockNeckColor,
            roughness = 0.65f,
            rimStrength = 0.03f,
            exactColorMode = 1f
        )

        // 5) Top capsule pusher button (exact snug height: center at R + 0.153*R)
        Matrix.setIdentityM(partModelMatrix, 0)
        Matrix.translateM(partModelMatrix, 0, 0f, clockCenterY + SceneDims.CLOCK_R * 1.153f, clockZ)
        Matrix.multiplyMM(partModelMatrix, 0, rootModelMatrix, 0, partModelMatrix, 0)
        drawPbrPart(
            mesh = clockTopBtnMesh,
            modelMatrix = partModelMatrix,
            baseColor = pal.clockTopBtnColor,
            highlightColor = pal.clockTopBtnHighlight,
            shadowColor = pal.clockTopBtnShadow,
            roughness = 0.58f,
            rimStrength = 0.04f,
            exactColorMode = 1f
        )

        // 6) Angled rounded-rect side pusher tab at 60° (2 o'clock, exact match to Parking Timer)
        Matrix.setIdentityM(partModelMatrix, 0)
        Matrix.translateM(partModelMatrix, 0, 0f, clockCenterY, clockZ)
        Matrix.rotateM(partModelMatrix, 0, -60f, 0f, 0f, 1f)
        Matrix.translateM(partModelMatrix, 0, 0f, SceneDims.CLOCK_R * 1.091f, 0f)
        Matrix.multiplyMM(partModelMatrix, 0, rootModelMatrix, 0, partModelMatrix, 0)
        drawPbrPart(
            mesh = clockSideBtnMesh,
            modelMatrix = partModelMatrix,
            baseColor = pal.clockSideBtnColor,
            highlightColor = pal.clockSideBtnHighlight,
            shadowColor = pal.clockSideBtnShadow,
            roughness = 0.56f,
            rimStrength = 0.04f,
            exactColorMode = 1f
        )

        // 4D. Three Sculpted 3D Beveled Matte Clay Cloud Badges (Zero Shadows, Automatic Hardware Z-Buffer Occlusion!)
        // Left badges spin slowly in opposite directions; right badge spins clockwise; inner icons remain completely still.
        // Top-Left Key Badge (Clockwise: -badgeSpinDeg around +Z)
        drawBadgePart(badge1Mesh, SceneDims.BADGE1_X, SceneDims.BADGE1_Y, -badgeSpinDeg, texBadgeKey, pal)
        // Bottom-Left Folder Badge (Counter-Clockwise: +badgeSpinDeg around +Z, opposite of Top-Left)
        drawBadgePart(badge2Mesh, SceneDims.BADGE2_X, SceneDims.BADGE2_Y, +badgeSpinDeg, texBadgeFolder, pal)
        // Middle-Right Crossed Tools Badge (Clockwise: -badgeSpinDeg around +Z)
        drawBadgePart(badge3Mesh, SceneDims.BADGE3_X, SceneDims.BADGE3_Y, -badgeSpinDeg, texBadgeTools, pal)
    }

    private fun drawBadgePart(
        mesh: GpuMesh?,
        bx: Float,
        by: Float,
        spinDeg: Float,
        iconTexId: Int,
        pal: Drawer3dPalette
    ) {
        Matrix.setIdentityM(partModelMatrix, 0)
        Matrix.translateM(partModelMatrix, 0, bx, by, SceneDims.BADGE_ANCHOR_Z)
        Matrix.rotateM(partModelMatrix, 0, spinDeg, 0f, 0f, 1f)
        Matrix.multiplyMM(partModelMatrix, 0, rootModelMatrix, 0, partModelMatrix, 0)
        val spinRad = Math.toRadians(spinDeg.toDouble()).toFloat()
        drawPbrPart(
            mesh = mesh,
            modelMatrix = partModelMatrix,
            baseColor = pal.badgeColor,
            highlightColor = pal.badgeHighlight,
            shadowColor = pal.badgeShadow,
            roughness = 0.62f,
            rimStrength = if (pal.isDark) 0.12f else 0.09f,
            texId = iconTexId,
            texSpinCos = cos(spinRad),
            texSpinSin = sin(spinRad)
        )
    }

    private fun drawPbrPart(
        mesh: GpuMesh?,
        modelMatrix: FloatArray,
        baseColor: Color,
        highlightColor: Color,
        shadowColor: Color,
        roughness: Float,
        rimStrength: Float,
        texId: Int = 0,
        texSpinCos: Float = 1f,
        texSpinSin: Float = 0f,
        enableGrooves: Boolean = false,
        grooveColor: Color = Color.Black,
        enableKnobAo: Boolean = false,
        enableClockAo: Boolean = false,
        exactColorMode: Float = 0f
    ) {
        if (mesh == null) return
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(pbrUMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(pbrUModel, 1, false, modelMatrix, 0)

        GLES20.glUniform3f(pbrUBaseColor, baseColor.red, baseColor.green, baseColor.blue)
        GLES20.glUniform3f(pbrUHighlightColor, highlightColor.red, highlightColor.green, highlightColor.blue)
        GLES20.glUniform3f(pbrUShadowColor, shadowColor.red, shadowColor.green, shadowColor.blue)
        GLES20.glUniform1f(pbrURoughness, roughness)
        GLES20.glUniform1f(pbrURimStrength, rimStrength)
        GLES20.glUniform1f(pbrUExactColorMode, exactColorMode)

        if (texId != 0) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLES20.glUniform1f(pbrUUseTex, 1f)
            GLES20.glUniform1f(pbrUTexSpinCos, texSpinCos)
            GLES20.glUniform1f(pbrUTexSpinSin, texSpinSin)
        } else {
            GLES20.glUniform1f(pbrUUseTex, 0f)
        }

        GLES20.glUniform1f(pbrUEnableGrooves, if (enableGrooves) 1f else 0f)
        if (enableGrooves) {
            GLES20.glUniform1f(pbrUGrooveY1, SceneDims.GROOVE_Y1)
            GLES20.glUniform1f(pbrUGrooveY2, SceneDims.GROOVE_Y2)
            GLES20.glUniform1f(pbrUGrooveHalfLen, SceneDims.HALF_W - SceneDims.GROOVE_INSET)
            GLES20.glUniform1f(pbrUGrooveRadius, SceneDims.GROOVE_RADIUS)
            GLES20.glUniform1f(pbrUFrontZ, SceneDims.HALF_D)
            GLES20.glUniform3f(pbrUGrooveColor, grooveColor.red, grooveColor.green, grooveColor.blue)
        }

        GLES20.glUniform1f(pbrUEnableKnobAo, if (enableKnobAo) 1f else 0f)
        if (enableKnobAo) {
            GLES20.glUniform1f(pbrUKnobY0, SceneDims.KNOB_Y0)
            GLES20.glUniform1f(pbrUKnobY1, SceneDims.KNOB_Y1)
            GLES20.glUniform1f(pbrUKnobY2, SceneDims.KNOB_Y2)
            GLES20.glUniform1f(pbrUKnobAoRadius, SceneDims.KNOB_RADIUS * 1.48f)
        }

        GLES20.glUniform1f(pbrUEnableClockAo, if (enableClockAo) 1f else 0f)
        if (enableClockAo) {
            GLES20.glUniform3f(pbrUClockAoPos, 0f, SceneDims.HALF_H, SceneDims.CLOCK_Z - 0.01f)
            GLES20.glUniform1f(pbrUClockAoRadius, SceneDims.CLOCK_R * 1.15f)
        }

        mesh.draw(pbrAPos, pbrANormal, pbrAUv)
    }

    private fun createProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    private fun releaseGlResources() {
        dresserMesh?.release()
        knobSphereMesh?.release()
        knobStemMesh?.release()
        clockCasingMesh?.release()
        clockDialMesh?.release()
        clockHourHandMesh?.release()
        clockMinuteHandMesh?.release()
        clockPivotMesh?.release()
        clockNeckMesh?.release()
        clockTopBtnMesh?.release()
        clockSideBtnMesh?.release()
        badge1Mesh?.release()
        badge2Mesh?.release()
        badge3Mesh?.release()
        floorShadowMesh?.release()
        underStandMaskMesh?.release()

        val texIds = intArrayOf(texBadgeKey, texBadgeFolder, texBadgeTools)
        GLES20.glDeleteTextures(texIds.size, texIds, 0)
        if (pbrProgram != 0) GLES20.glDeleteProgram(pbrProgram)
        if (shadowProgram != 0) GLES20.glDeleteProgram(shadowProgram)
        if (maskProgram != 0) GLES20.glDeleteProgram(maskProgram)
    }

    companion object {
        private const val EGL_CONTEXT_CLIENT_VERSION = 0x3098
        private const val EGL_OPENGL_ES2_BIT = 4

        private const val PBR_VERTEX_SHADER = """
            attribute vec3 aPos;
            attribute vec3 aNormal;
            attribute vec2 aUv;

            uniform mat4 uMvp;
            uniform mat4 uModel;

            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec3 vWorldUp;
            varying vec3 vLocalPos;
            varying vec3 vLocalNormal;
            varying vec2 vUv;

            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                vWorldPos = worldPos.xyz;
                vWorldNormal = normalize(mat3(uModel) * aNormal);
                vWorldUp = normalize(mat3(uModel) * vec3(0.0, 1.0, 0.0));
                vLocalPos = aPos;
                vLocalNormal = normalize(aNormal);
                vUv = aUv;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val PBR_FRAGMENT_SHADER = """
            precision highp float;

            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec3 vWorldUp;
            varying vec3 vLocalPos;
            varying vec3 vLocalNormal;
            varying vec2 vUv;

            uniform vec3 uCameraPos;
            uniform vec3 uBaseColor;
            uniform vec3 uHighlightColor;
            uniform vec3 uShadowColor;
            uniform float uRoughness;
            uniform float uRimStrength;
            uniform float uDarkMode;
            uniform float uUseTex;
            uniform sampler2D uTex;
            uniform float uTexSpinCos;
            uniform float uTexSpinSin;
            uniform float uExactColorMode;
            uniform float uClockDialRadius;

            uniform float uEnableGrooves;
            uniform float uGrooveY1;
            uniform float uGrooveY2;
            uniform float uGrooveHalfLen;
            uniform float uGrooveRadius;
            uniform float uFrontZ;
            uniform vec3 uGrooveColor;

            uniform float uEnableKnobAo;
            uniform float uKnobY0;
            uniform float uKnobY1;
            uniform float uKnobY2;
            uniform float uKnobAoRadius;

            uniform float uEnableClockAo;
            uniform vec3 uClockAoPos;
            uniform float uClockAoRadius;

            float sdHorizontalSegment(vec2 p, float halfLen, float yPos) {
                vec2 q = vec2(max(abs(p.x) - halfLen, 0.0), p.y - yPos);
                return length(q);
            }

            vec3 acesSoftToneMap(vec3 x) {
                // Gentle studio ACES filmic shoulder preserving exact theme hues while keeping highlights velvety
                vec3 mapped = (x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14);
                return mix(x, clamp(mapped, 0.0, 1.0), 0.22);
            }

            void main() {
                vec3 N = normalize(vWorldNormal);
                vec3 localN = normalize(vLocalNormal);
                vec3 V = normalize(uCameraPos - vWorldPos);

                // Mode 3: True 3D Recessed Stopwatch Dial Floor (exact diagonal gradient of Parking Timer, zero texture!)
                if (uExactColorMode > 2.5) {
                    vec2 p = vLocalPos.xy / max(uClockDialRadius, 0.001);
                    vec2 gStart = vec2(-0.4, 0.9);
                    vec2 gVec = vec2(1.0, -1.8);
                    float t = clamp(dot(p - gStart, gVec) / dot(gVec, gVec), 0.0, 1.0);
                    vec3 dialCol = (t < 0.5)
                        ? mix(uHighlightColor, uBaseColor, t * 2.0)
                        : mix(uBaseColor, uShadowColor, (t - 0.5) * 2.0);
                    // Subtle 3D recessed inner-bezel pocket contact AO around outer dial perimeter
                    float bezelAo = smoothstep(0.84, 1.02, length(p)) * 0.10;
                    // Gentle 3D turn shading when rotating (exact 1.0 at straight-on 0°)
                    float turnShade = mix(0.84, 1.0, clamp(dot(N, V), 0.0, 1.0));
                    gl_FragColor = vec4(clamp(dialCol * (1.0 - bezelAo) * turnShade, 0.0, 1.0), 1.0);
                    return;
                }

                // Front-top studio key light (slightly top-left biased for exact 3D stopwatch parts)
                vec3 L = (uExactColorMode > 0.5)
                    ? normalize(vec3(-0.26, 0.68, 0.68))
                    : normalize(vec3(0.0, 0.72, 0.69));

                float grooveMask = 0.0;
                float grooveLipBoost = 0.0;

                // Analytical infinite-resolution 3D carved clay grooves on cabinet front face
                if (uEnableGrooves > 0.5 && localN.z > 0.75 && vLocalPos.z > uFrontZ - 0.12) {
                    float d1 = sdHorizontalSegment(vLocalPos.xy, uGrooveHalfLen, uGrooveY1);
                    float d2 = sdHorizontalSegment(vLocalPos.xy, uGrooveHalfLen, uGrooveY2);
                    float d = min(d1, d2);
                    float nearestY = (d1 < d2) ? uGrooveY1 : uGrooveY2;

                    float r = uGrooveRadius;
                    if (d < r * 2.2) {
                        float dy = (vLocalPos.y - nearestY) / r;
                        float inside = 1.0 - smoothstep(r * 0.45, r * 1.18, d);
                        grooveMask = inside;

                        // Smooth curved groove lip catch-light below the groove & soft rolloff above
                        float lowerLip = smoothstep(r * 0.75, r * 1.15, d) * (1.0 - smoothstep(r * 1.15, r * 2.1, d));
                        if (vLocalPos.y < nearestY) {
                            grooveLipBoost = lowerLip * clamp(-dy * 0.75, 0.0, 1.0);
                        }
                        // Perturb normal smoothly inside carved channel in world space
                        float tiltY = clamp(-dy, -1.0, 1.0) * 0.65 * inside;
                        N = normalize(N + vWorldUp * tiltY);
                    }
                }

                // Wrapped matte-clay diffuse lighting (ultra-smooth C1 tonal rolloff, zero chalky washout)
                float ndl = dot(N, L);
                float rawDiff = clamp((ndl + 0.24) / 1.24, 0.0, 1.0);
                float wrapDiff = mix(rawDiff, rawDiff * rawDiff * (3.0 - 2.0 * rawDiff), 0.30);

                // Smooth 3-point tonal palette ramp
                vec3 albedo;
                if (uExactColorMode > 0.5) {
                    // Exact Parking Timer color balance for 3D casing, pushers, and 3D hands
                    float cDiff = clamp((ndl + 0.30) / 1.30, 0.0, 1.0);
                    if (cDiff < 0.55) {
                        float t = cDiff / 0.55;
                        albedo = mix(uShadowColor, uBaseColor, t * t * (3.0 - 2.0 * t));
                    } else {
                        float t = (cDiff - 0.55) / 0.45;
                        albedo = mix(uBaseColor, uHighlightColor, t * t * (3.0 - 2.0 * t));
                    }
                } else if (wrapDiff < 0.72) {
                    // Front face (wrapDiff ~ 0.76) stays anchored at rich uBaseColor; sides roll cleanly to uShadowColor
                    float t = wrapDiff / 0.72;
                    albedo = mix(uShadowColor, uBaseColor, t * t * (3.0 - 2.0 * t));
                } else {
                    float t = (wrapDiff - 0.72) / 0.28;
                    albedo = mix(uBaseColor, uHighlightColor, t * t * (3.0 - 2.0 * t));
                }

                // Subtle top-shoulder studio cushion on front face for sculpted volume without washing out the midtone
                if (uEnableGrooves > 0.5 && localN.z > 0.75) {
                    float topFactor = smoothstep(0.55, 1.08, vLocalPos.y);
                    albedo = mix(albedo, uHighlightColor, topFactor * 0.10);
                }

                // Apply analytical carved groove shading & subtle warm catch-light lip
                if (grooveMask > 0.001) {
                    albedo = mix(albedo, uGrooveColor, grooveMask * (uDarkMode > 0.5 ? 0.64 : 0.52));
                }
                if (grooveLipBoost > 0.001) {
                    albedo = mix(albedo, uHighlightColor + vec3(0.05), grooveLipBoost * (uDarkMode > 0.5 ? 0.22 : 0.24));
                }

                // Soft downward radial contact AO below the 3 spherical knobs
                if (uEnableKnobAo > 0.5 && localN.z > 0.75 && vLocalPos.z > uFrontZ - 0.12) {
                    float dk0 = length(vec2(vLocalPos.x, vLocalPos.y - (uKnobY0 - 0.045)));
                    float dk1 = length(vec2(vLocalPos.x, vLocalPos.y - (uKnobY1 - 0.045)));
                    float dk2 = length(vec2(vLocalPos.x, vLocalPos.y - (uKnobY2 - 0.045)));
                    float dk = min(dk0, min(dk1, dk2));
                    float ao = 1.0 - smoothstep(0.0, uKnobAoRadius, dk);
                    albedo *= (1.0 - ao * ao * (uDarkMode > 0.5 ? 0.30 : 0.22));
                }

                // Soft contact AO shadow directly underneath the stopwatch on the top surface
                if (uEnableClockAo > 0.5 && localN.y > 0.70) {
                    vec2 dc = vec2((vLocalPos.x - uClockAoPos.x) * 0.92, (vLocalPos.z - uClockAoPos.z) * 1.45);
                    float distC = length(dc);
                    float aoC = 1.0 - smoothstep(0.0, uClockAoRadius, distC);
                    albedo *= (1.0 - aoC * aoC * (uDarkMode > 0.5 ? 0.30 : 0.22));
                }

                // GGX satin-matte specular highlight tinted toward highlight hue (prevents milky white washout!)
                vec3 H = normalize(L + V);
                float ndh = max(dot(N, H), 0.0);
                float alpha = uRoughness * uRoughness;
                float a2 = alpha * alpha;
                float denom = (ndh * ndh * (a2 - 1.0) + 1.0);
                float D = a2 / (3.14159265 * denom * denom + 0.0001);
                float fresnel = 0.04 + 0.96 * pow(1.0 - max(dot(V, H), 0.0), 5.0);
                float spec = clamp(D * fresnel * 0.16 * max(ndl, 0.0), 0.0, 0.18);

                // Soft studio rim sheen on curved bevels
                float rim = pow(1.0 - max(dot(N, V), 0.0), 3.4) * uRimStrength * 0.72 * clamp(N.y * 0.5 + 0.65, 0.2, 1.0);

                float specScale = (uExactColorMode > 0.5) ? 0.16 : 0.42;
                vec3 specTint = mix(uHighlightColor, vec3(1.0), 0.32);
                vec3 litColor = albedo + specTint * (spec * specScale) + uHighlightColor * rim;

                // Composite crisp premultiplied CanvasTexture onto the 3 matte clay badge front faces,
                // counter-rotating the UV coordinates by the badge's 3D Z spin so the inner icon stays completely still.
                if (uUseTex > 0.5 && vUv.x >= 0.0 && vUv.x <= 1.0 && vUv.y >= 0.0 && vUv.y <= 1.0) {
                    vec2 d = vec2(vUv.x - 0.5, 0.5 - vUv.y);
                    vec2 rotD = vec2(
                        d.x * uTexSpinCos - d.y * uTexSpinSin,
                        d.x * uTexSpinSin + d.y * uTexSpinCos
                    );
                    vec2 sampleUv = vec2(0.5 + rotD.x, 0.5 - rotD.y);
                    if (sampleUv.x >= 0.0 && sampleUv.x <= 1.0 && sampleUv.y >= 0.0 && sampleUv.y <= 1.0) {
                        vec4 tex = texture2D(uTex, sampleUv);
                        float texLight = mix(0.90, 1.02, wrapDiff);
                        litColor = litColor * (1.0 - tex.a) + tex.rgb * texLight;
                    }
                }

                gl_FragColor = vec4(clamp(litColor, 0.0, 1.0), 1.0);
            }
        """

        private const val SHADOW_VERTEX_SHADER = """
            attribute vec3 aPos;
            attribute vec2 aUv;
            uniform mat4 uMvp;
            varying vec2 vUv;
            void main() {
                vUv = aUv;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val SHADOW_FRAGMENT_SHADER = """
            precision highp float;
            varying vec2 vUv;
            uniform float uPeakAlpha;
            uniform vec3 uShadowRgb;

            void main() {
                // vUv.x in [-1, 1] across shadow plane width (cabinet feet span |x| <= 0.641, arch opening |x| <= 0.333)
                // vUv.y in [0, 1] strictly behind cabinet back edge (z = -halfD) stretching backwards (-Z)
                float distBack = clamp(vUv.y, 0.0, 1.0);
                float ax = abs(vUv.x);

                // 1. Anchored Contact Occlusion Umbra right behind the two solid rear legs
                float contactLat = 1.0 - smoothstep(0.57, 0.69, ax);
                contactLat = contactLat * contactLat * (3.0 - 2.0 * contactLat);
                // Subtle light-bleed brightening behind the central front-to-back arch opening near contact
                float archGap = 1.0 - smoothstep(0.24, 0.37, ax);
                float archBleed = mix(1.0, 0.76, archGap * exp(-distBack * 6.5));
                float contactDecay = exp(-distBack * 11.5);
                float contactAlpha = contactLat * contactDecay * archBleed * 0.56;

                // 2. Physically Expanding Area-Light Cast Penumbra stretching smoothly backwards
                float coreHalfW = mix(0.55, 0.22, distBack);
                float outerHalfW = mix(0.69, 0.98, pow(distBack, 0.82));
                float bodyLat = 1.0 - smoothstep(coreHalfW, outerHalfW, ax);
                bodyLat = bodyLat * bodyLat * (3.0 - 2.0 * bodyLat);

                // Natural exponential studio attenuation + smooth elliptical far dissipation (zero quad clipping)
                float expFalloff = exp(-2.35 * distBack);
                float farRound = 1.0 - smoothstep(0.56, 1.0, distBack + ax * ax * 0.30);
                float bodyAlpha = bodyLat * expFalloff * farRound * archBleed * 0.68;

                // Combine contact umbra + cast penumbra smoothly, with micro-feather at z = -halfD to prevent edge aliasing
                float nearFeather = smoothstep(0.0, 0.014, distBack);
                float combined = (1.0 - (1.0 - contactAlpha) * (1.0 - bodyAlpha)) * nearFeather;
                float alpha = clamp(uPeakAlpha * combined, 0.0, 0.72);

                // Premultiplied studio shadow color for clean transparent TextureView compositing
                gl_FragColor = vec4(uShadowRgb * alpha, alpha);
            }
        """

        private const val MASK_VERTEX_SHADER = """
            attribute vec3 aPos;
            uniform mat4 uMvp;
            void main() {
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val MASK_FRAGMENT_SHADER = """
            precision mediump float;
            void main() {
                gl_FragColor = vec4(0.0);
            }
        """
    }
}

/**
 * Exact shared 3D world-space proportions matching the hero badge composition.
 */
private object SceneDims {
    const val FOV_Y = 23f
    const val CAM_DIST = 9.0f
    const val CAM_LOOK_Y = 0.22f

    const val DRESSER_W = 2.24f
    const val DRESSER_H = 2.18f
    const val DRESSER_D = 1.075f
    const val HALF_W = DRESSER_W * 0.5f
    const val HALF_H = DRESSER_H * 0.5f
    const val HALF_D = DRESSER_D * 0.5f

    const val CORNER_R = 0.27f
    const val FOOT_R = 0.095f
    const val ARCH_CUTOUT_W = DRESSER_W * 0.52f
    const val ARCH_HALF_W = ARCH_CUTOUT_W * 0.5f
    const val ARCH_CUTOUT_H = DRESSER_H * 0.13f
    const val ARCH_APEX_Y = -HALF_H + ARCH_CUTOUT_H * 0.78f
    const val SIDE_ARCH_HALF_Z = DRESSER_D * 0.255f
    const val SIDE_ARCH_H = (ARCH_APEX_Y - (-HALF_H)) * 0.56f

    const val USABLE_H = DRESSER_H - ARCH_CUTOUT_H
    const val DRAWER_H = USABLE_H / 3f

    // Grooves on front face (OpenGL +Y is UP!)
    const val GROOVE_Y1 = HALF_H - DRAWER_H
    const val GROOVE_Y2 = HALF_H - DRAWER_H * 2f
    const val GROOVE_INSET = 0.11f
    const val GROOVE_RADIUS = 0.026f

    // 3 Centered Knobs
    const val KNOB_RADIUS = 0.088f
    const val KNOB_PROTRUSION = 0.068f
    const val KNOB_Y0 = HALF_H - DRAWER_H * 0.5f
    const val KNOB_Y1 = HALF_H - DRAWER_H * 1.5f
    const val KNOB_Y2 = HALF_H - DRAWER_H * 2.5f

    // True 3D-modeled Stopwatch Clock physically seated on top of drawer at all angles (zero gap, zero overlap at 0°!)
    const val CLOCK_R = DRESSER_W * 0.132f
    const val CLOCK_DIAL_R = CLOCK_R * 0.84f
    const val CLOCK_DEPTH = 0.155f
    const val CLOCK_RECESS_DEPTH = 0.026f
    // Front rim of clock aligns with front top plateau edge (HALF_D - 0.065) so 0° has zero overlap & zero detachment
    const val CLOCK_Z = HALF_D - 0.065f - CLOCK_DEPTH * 0.5f
    const val CLOCK_PHYSICAL_Y = HALF_H + CLOCK_R - 0.006f

    // 3 Sculpted 3D Badges anchored at z = 0 with tangent alignment at 0° so hardware Z-buffer
    // cleanly hides the inner portion behind the rotating drawer with zero pop at 0°
    const val BADGE_ANCHOR_Z = 0f
    const val BADGE_HALF_D = 0.075f
    private val S_ZERO_BADGE = (CAM_DIST - HALF_D) / (CAM_DIST - BADGE_ANCHOR_Z)
    const val BADGE1_R = 0.455f
    const val BADGE_SCALLOP_MAX = 0.450f
    const val BADGE_SCALLOP_MIN = 0.370f

    val BADGE1_X = -(HALF_W / S_ZERO_BADGE) - BADGE1_R * 0.945f
    const val BADGE1_Y = HALF_H - DRAWER_H * 0.50f
    val BADGE2_X = -(HALF_W / S_ZERO_BADGE) - BADGE_SCALLOP_MAX * 0.985f
    const val BADGE2_Y = HALF_H - DRAWER_H * 2.45f
    val BADGE3_X = (HALF_W / S_ZERO_BADGE) + BADGE_SCALLOP_MAX * 0.985f
    const val BADGE3_Y = HALF_H - DRAWER_H * 1.50f

    // Long back-cast floor shadow strictly behind z = -halfD
    const val SHADOW_LENGTH = DRESSER_D * 2.45f
}

/**
 * Procedural 3D mesh generator producing smooth, watertight, beveled composite models.
 */
private object Drawer3dGeometryBuilder {

    private class FloatBuf(initialCap: Int = 2048) {
        private var data = FloatArray(initialCap)
        var size = 0
            private set

        fun add(v: Float) {
            if (size == data.size) {
                data = data.copyOf(data.size * 2)
            }
            data[size++] = v
        }

        fun toTrimmedArray(): FloatArray = data.copyOf(size)
    }

    private class ShortBuf(initialCap: Int = 4096) {
        private var data = ShortArray(initialCap)
        var size = 0
            private set

        fun add(v: Short) {
            if (size == data.size) {
                data = data.copyOf(data.size * 2)
            }
            data[size++] = v
        }

        fun toTrimmedArray(): ShortArray = data.copyOf(size)
    }

    private class Builder {
        val verts = FloatBuf(2048)
        val inds = ShortBuf(4096)

        fun addVertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float = -1f, v: Float = -1f): Short {
            val idx = (verts.size / 8).toShort()
            verts.add(x); verts.add(y); verts.add(z)
            verts.add(nx); verts.add(ny); verts.add(nz)
            verts.add(u); verts.add(v)
            return idx
        }

        fun addTri(a: Short, b: Short, c: Short) {
            inds.add(a); inds.add(b); inds.add(c)
        }

        fun addQuad(a: Short, b: Short, c: Short, d: Short) {
            inds.add(a); inds.add(b); inds.add(c)
            inds.add(a); inds.add(c); inds.add(d)
        }

        fun build(): MeshData = MeshData(verts.toTrimmedArray(), inds.toTrimmedArray())
    }

    /**
     * Exact analytical Y-top of the cabinet silhouette for any x in [-halfW, +halfW].
     */
    private fun cabinetTopY(x: Float, hw: Float, hh: Float, cornerR: Float): Float {
        val ax = abs(x)
        val inner = hw - cornerR
        if (ax <= inner) return hh
        val dx = (ax - inner).coerceIn(0f, cornerR)
        val dy = sqrt(max(0f, cornerR * cornerR - dx * dx))
        return (hh - cornerR) + dy
    }

    /**
     * Exact analytical Y-bottom of the cabinet silhouette (rounded feet + smooth bottom arch) for any x in [-halfW, +halfW].
     */
    private fun cabinetBotY(x: Float, hw: Float, hh: Float, footR: Float, archHalfW: Float, archApexY: Float): Float {
        val ax = abs(x)
        val archEdge = archHalfW.coerceAtMost(hw - footR - 0.02f)
        if (ax < archEdge) {
            val t = (ax / archEdge).coerceIn(0f, 1f)
            // Smooth cosine-cubic bell arch matching the front arch silhouette
            val lift = 0.5f * (1f + cos(t * PI.toFloat()))
            val smoothLift = lift * lift * (3f - 2f * lift) * 0.45f + lift * 0.55f
            return -hh + (archApexY - (-hh)) * smoothLift
        }
        val innerFoot = hw - footR
        if (ax <= innerFoot) return -hh
        val dx = (ax - innerFoot).coerceIn(0f, footR)
        val dy = sqrt(max(0f, footR * footR - dx * dx))
        return (-hh + footR) - dy
    }

    /**
     * Builds the watertight, smooth-beveled 3-drawer cabinet body with uniform rounded front & back bevels,
     * front/back arches, and matching side-panel arches for a seamless 4-leg sculpted silhouette.
     */
    fun buildBeveledDresser(): MeshData {
        val b = Builder()
        val hw = SceneDims.HALF_W
        val hh = SceneDims.HALF_H
        val hd = SceneDims.HALF_D
        val cR = SceneDims.CORNER_R
        val fR = SceneDims.FOOT_R
        val aHW = SceneDims.ARCH_HALF_W
        val aApex = SceneDims.ARCH_APEX_Y
        val archH = aApex - (-hh)
        val sideArchHalfZ = SceneDims.SIDE_ARCH_HALF_Z
        val sideArchH = SceneDims.SIDE_ARCH_H
        val footTopY = -hh + fR
        val sideWallBlendSpan = 0.38f

        // 1. Build closed 2D perimeter contour in CW order (x, y) with smooth lower-side subdivisions
        val contourX = ArrayList<Float>(180)
        val contourY = ArrayList<Float>(180)
        fun addPt(x: Float, y: Float) {
            if (contourX.isNotEmpty()) {
                val dx = x - contourX.last()
                val dy = y - contourY.last()
                if (dx * dx + dy * dy < 1e-6f) return
            }
            contourX.add(x)
            contourY.add(y)
        }

        // Top-right corner arc: 90° -> 0°
        val topSteps = 22
        val footSteps = 10
        val archSteps = 24
        val wallSubSteps = 6
        for (s in 0..topSteps) {
            val th = (PI * 0.5 - PI * 0.5 * s / topSteps).toFloat()
            addPt((hw - cR) + cR * cos(th), (hh - cR) + cR * sin(th))
        }
        // Lower right vertical side wall subdivisions (smoothly absorbs side-arch lift without stretching)
        for (s in 0 until wallSubSteps) {
            val t = s.toFloat() / wallSubSteps
            addPt(hw, footTopY + sideWallBlendSpan * (1f - t))
        }
        // Bottom-right foot arc: 0° -> -90°
        for (s in 0..footSteps) {
            val th = (-PI * 0.5 * s / footSteps).toFloat()
            addPt((hw - fR) + fR * cos(th), (-hh + fR) + fR * sin(th))
        }
        // Bottom arch: +aHW -> -aHW
        for (s in 0..archSteps) {
            val x = aHW - (2f * aHW) * (s.toFloat() / archSteps)
            addPt(x, cabinetBotY(x, hw, hh, fR, aHW, aApex))
        }
        // Bottom-left foot arc: -90° -> -180°
        for (s in 0..footSteps) {
            val th = (-PI * 0.5 - PI * 0.5 * s / footSteps).toFloat()
            addPt((-hw + fR) + fR * cos(th), (-hh + fR) + fR * sin(th))
        }
        // Lower left vertical side wall subdivisions (symmetric to right side)
        for (s in 1..wallSubSteps) {
            val t = s.toFloat() / wallSubSteps
            addPt(-hw, footTopY + sideWallBlendSpan * t)
        }
        // Top-left corner arc: 180° -> 90°
        for (s in 0..topSteps) {
            val th = (PI - PI * 0.5 * s / topSteps).toFloat()
            addPt((-hw + cR) + cR * cos(th), (hh - cR) + cR * sin(th))
        }

        val nPts = contourX.size
        val cNx = FloatArray(nPts)
        val cNy = FloatArray(nPts)
        for (i in 0 until nPts) {
            val prev = (i - 1 + nPts) % nPts
            val next = (i + 1) % nPts
            // Contour is CW in XY (top-right -> bottom-right -> bottom-left -> top-left),
            // so tangent T = next - prev has outward normal (-Ty, Tx)
            val tx = contourX[next] - contourX[prev]
            val ty = contourY[next] - contourY[prev]
            val len = sqrt(tx * tx + ty * ty).coerceAtLeast(1e-5f)
            cNx[i] = -ty / len
            cNy[i] = tx / len
        }

        // 2. Smooth depth rings:
        //    - Uniform back bevel (0.080f < FOOT_R = 0.095f: zero corner pinching or bottom-back corner flare!)
        //    - Multi-ring body span sculpting smooth side arches on both left & right panels
        //    - Uniform subtle front pillow bevel (0.065f)
        val backBevel = 0.080f
        val frontBevel = 0.065f
        val backSteps = 8
        val frontSteps = 5
        val sideArchSteps = 24
        val zBackEnd = -hd + backBevel
        val zFrontStart = hd - frontBevel

        val midZs = ArrayList<Float>(sideArchSteps + 5).apply {
            // Solid back leg anchor + smooth transition to side arch start
            add(zBackEnd + (-sideArchHalfZ - zBackEnd) * 0.5f)
            for (k in 0..sideArchSteps) {
                add(-sideArchHalfZ + (2f * sideArchHalfZ) * (k.toFloat() / sideArchSteps))
            }
            // Solid front leg anchor
            add(sideArchHalfZ + (zFrontStart - sideArchHalfZ) * 0.5f)
        }

        val midStartRing = backSteps + 1
        val midEndRing = midStartRing + midZs.size - 1
        val ringCount = (backSteps + 1) + midZs.size + (frontSteps + 1)
        val ringZ = FloatArray(ringCount)
        val ringInset = FloatArray(ringCount)
        val ringNz = FloatArray(ringCount)
        val ringXy = FloatArray(ringCount)

        var rIdx = 0
        for (k in 0..backSteps) {
            val phi = (PI * 0.5 * k / backSteps).toFloat()
            ringZ[rIdx] = -hd + backBevel * (1f - cos(phi))
            ringInset[rIdx] = backBevel * (1f - sin(phi))
            ringNz[rIdx] = -cos(phi)
            ringXy[rIdx] = sin(phi)
            rIdx++
        }
        for (zMid in midZs) {
            ringZ[rIdx] = zMid
            ringInset[rIdx] = 0f
            ringNz[rIdx] = 0f
            ringXy[rIdx] = 1f
            rIdx++
        }
        for (k in 0..frontSteps) {
            val phi = (PI * 0.5 * k / frontSteps).toFloat()
            ringZ[rIdx] = (hd - frontBevel) + frontBevel * sin(phi)
            ringInset[rIdx] = frontBevel * (1f - cos(phi))
            ringNz[rIdx] = sin(phi)
            ringXy[rIdx] = cos(phi)
            rIdx++
        }

        // Precompute full 3D position grid (ringCount x nPts) so mid-Z side-arch normals are exact C1 3D surface normals
        val posX = FloatArray(ringCount * nPts)
        val posY = FloatArray(ringCount * nPts)
        val posZ = FloatArray(ringCount * nPts)
        val backCapX = FloatArray(nPts)
        val backCapY = FloatArray(nPts)
        val frontCapX = FloatArray(nPts)
        val frontCapY = FloatArray(nPts)

        for (r in 0 until ringCount) {
            val z = ringZ[r]
            val inset = ringInset[r]
            // Smooth cosine-cubic side arch lift along Z (exact same bell curve profile as front arch)
            val sideLift = if (abs(z) < sideArchHalfZ) {
                val tz = (abs(z) / sideArchHalfZ).coerceIn(0f, 1f)
                val l = 0.5f * (1f + cos(tz * PI.toFloat()))
                sideArchH * (l * l * (3f - 2f * l) * 0.45f + l * 0.55f)
            } else {
                0f
            }

            val rowOffset = r * nPts
            for (i in 0 until nPts) {
                val x0 = contourX[i]
                val y0 = contourY[i]
                val px = x0 - cNx[i] * inset
                var py = y0 - cNy[i] * inset

                if (sideLift > 0f && y0 < footTopY + sideWallBlendSpan) {
                    val dyLift = when {
                        // Rounded bottom feet & bottom underside arch
                        cNy[i] < -0.05f || y0 <= footTopY -> {
                            if (abs(x0) < aHW) {
                                // Smooth vaulted underside merging front arch & side arch cleanly
                                val frontLift = (y0 - (-hh)).coerceAtLeast(0f)
                                val archRatio = (frontLift / (archH * 1.05f)).coerceIn(0f, 1f)
                                sideLift * (1f - archRatio * 0.72f)
                            } else {
                                // Preserve exact plump rounded foot bevel along left & right side arches
                                sideLift
                            }
                        }
                        // Lower vertical side wall smoothly compresses above the side arch
                        else -> {
                            val tWall = ((y0 - footTopY) / sideWallBlendSpan).coerceIn(0f, 1f)
                            sideLift * (1f - tWall)
                        }
                    }
                    py += dyLift
                }

                posX[rowOffset + i] = px
                posY[rowOffset + i] = py
                posZ[rowOffset + i] = z

                if (r == 0) {
                    backCapX[i] = px
                    backCapY[i] = py
                } else if (r == ringCount - 1) {
                    frontCapX[i] = px
                    frontCapY[i] = py
                }
            }
        }

        // Emit vertices with exact analytical bevel normals on front/back bevels and exact finite-difference
        // 3D outward surface normals (dP/dr x dP/di) across the sculpted mid-Z side-arch span
        val ringVertStart = IntArray(ringCount)
        for (r in 0 until ringCount) {
            ringVertStart[r] = b.verts.size / 8
            val rowOffset = r * nPts
            val isMidRing = r in midStartRing..midEndRing
            val nzRing = ringNz[r]
            val xyS = ringXy[r]

            for (i in 0 until nPts) {
                val idx = rowOffset + i
                val px = posX[idx]
                val py = posY[idx]
                val pz = posZ[idx]

                val nx: Float
                val ny: Float
                val nz: Float
                if (isMidRing) {
                    val prevR = (r - 1) * nPts + i
                    val nextR = (r + 1) * nPts + i
                    val prevI = rowOffset + (i - 1 + nPts) % nPts
                    val nextI = rowOffset + (i + 1) % nPts

                    val drx = posX[nextR] - posX[prevR]
                    val dry = posY[nextR] - posY[prevR]
                    val drz = posZ[nextR] - posZ[prevR]

                    val dix = posX[nextI] - posX[prevI]
                    val diy = posY[nextI] - posY[prevI]
                    val diz = posZ[nextI] - posZ[prevI]

                    // Outward normal: T_r (+Z) x T_i (CW contour in XY)
                    val cx = dry * diz - drz * diy
                    val cy = drz * dix - drx * diz
                    val cz = drx * diy - dry * dix
                    val cLen = sqrt(cx * cx + cy * cy + cz * cz).coerceAtLeast(1e-5f)
                    nx = cx / cLen
                    ny = cy / cLen
                    nz = cz / cLen
                } else {
                    val bx = cNx[i] * xyS
                    val by = cNy[i] * xyS
                    val nLen = sqrt(bx * bx + by * by + nzRing * nzRing).coerceAtLeast(1e-5f)
                    nx = bx / nLen
                    ny = by / nLen
                    nz = nzRing / nLen
                }
                b.addVertex(px, py, pz, nx, ny, nz)
            }
        }

        for (r in 0 until ringCount - 1) {
            val s0 = ringVertStart[r]
            val s1 = ringVertStart[r + 1]
            for (i in 0 until nPts) {
                val next = (i + 1) % nPts
                b.addQuad(
                    (s0 + i).toShort(),
                    (s1 + i).toShort(),
                    (s1 + next).toShort(),
                    (s0 + next).toShort()
                )
            }
        }

        // 3. 100% Watertight Star-Shaped Front & Back Caps directly sharing the exact bevel boundary coordinates
        // Every point on the cabinet contour (including the bottom arch) is strictly star-shaped from (0, 0.15)
        fun addWatertightCap(capX: FloatArray, capY: FloatArray, zPos: Float, nzSign: Float) {
            val centerIdx = b.addVertex(0f, 0.15f, zPos, 0f, 0f, nzSign)
            val startIdx = b.verts.size / 8
            for (i in 0 until nPts) {
                b.addVertex(capX[i], capY[i], zPos, 0f, 0f, nzSign)
            }
            for (i in 0 until nPts) {
                val next = (i + 1) % nPts
                if (nzSign > 0f) {
                    // Contour is CW in XY, so (center, next, i) is CCW facing +Z
                    b.addTri(centerIdx, (startIdx + next).toShort(), (startIdx + i).toShort())
                } else {
                    b.addTri(centerIdx, (startIdx + i).toShort(), (startIdx + next).toShort())
                }
            }
        }

        addWatertightCap(frontCapX, frontCapY, hd, 1f)
        addWatertightCap(backCapX, backCapY, -hd, -1f)

        return b.build()
    }

    /**
     * Smooth UV Sphere for the 3 plump matte clay drawer knobs.
     */
    fun buildUvSphere(radius: Float, slices: Int, stacks: Int): MeshData {
        val b = Builder()
        for (st in 0..stacks) {
            val phi = (PI * st / stacks).toFloat()
            val y = cos(phi)
            val r = sin(phi)
            for (sl in 0..slices) {
                val theta = (2.0 * PI * sl / slices).toFloat()
                val x = r * cos(theta)
                val z = r * sin(theta)
                b.addVertex(x * radius, y * radius, z * radius, x, y, z)
            }
        }
        val row = slices + 1
        for (st in 0 until stacks) {
            for (sl in 0 until slices) {
                val a = (st * row + sl).toShort()
                val c = ((st + 1) * row + sl).toShort()
                b.addQuad(a, c, (c + 1).toShort(), (a + 1).toShort())
            }
        }
        return b.build()
    }

    fun buildCylinderZ(radius: Float, length: Float, segs: Int): MeshData {
        val b = Builder()
        val halfL = length * 0.5f
        for (s in 0..segs) {
            val th = (2.0 * PI * s / segs).toFloat()
            val c = cos(th)
            val sn = sin(th)
            b.addVertex(c * radius, sn * radius, -halfL, c, sn, 0f)
            b.addVertex(c * radius, sn * radius, halfL, c, sn, 0f)
        }
        for (s in 0 until segs) {
            val i = (s * 2).toShort()
            b.addQuad(i, (i + 1).toShort(), (i + 3).toShort(), (i + 2).toShort())
        }
        return b.build()
    }

    fun buildCylinderY(radius: Float, height: Float, segs: Int): MeshData {
        val b = Builder()
        val halfH = height * 0.5f
        for (s in 0..segs) {
            val th = (2.0 * PI * s / segs).toFloat()
            val c = cos(th)
            val sn = sin(th)
            b.addVertex(c * radius, -halfH, sn * radius, c, 0f, sn)
            b.addVertex(c * radius, halfH, sn * radius, c, 0f, sn)
        }
        for (s in 0 until segs) {
            val i = (s * 2).toShort()
            b.addQuad(i, (i + 2).toShort(), (i + 3).toShort(), (i + 1).toShort())
        }
        return b.build()
    }

    /**
     * True 3D lathe-revolved hollow stopwatch casing with rounded outer bevel, raised front bezel ring
     * (16% thickness matching Parking Timer), and recessed 3D inner dial pocket.
     */
    fun buildRecessedStopwatchCasing(
        outerR: Float,
        innerR: Float,
        depth: Float,
        recessDepth: Float,
        outerBevel: Float,
        innerBevel: Float,
        segs: Int
    ): MeshData {
        val b = Builder()
        val halfD = depth * 0.5f
        val dialZ = halfD - recessDepth
        val oBr = min(outerBevel, min((outerR - innerR) * 0.45f, halfD * 0.8f))
        val iBr = min(innerBevel, min((outerR - innerR) * 0.35f, recessDepth * 0.75f))

        val profR = ArrayList<Float>()
        val profZ = ArrayList<Float>()
        val profNr = ArrayList<Float>()
        val profNz = ArrayList<Float>()

        val outerSteps = 5
        val innerSteps = 4

        // Back center -> back outer bevel
        profR.add(0f); profZ.add(-halfD); profNr.add(0f); profNz.add(-1f)
        for (k in 0..outerSteps) {
            val phi = (PI * 0.5 * k / outerSteps).toFloat()
            profR.add((outerR - oBr) + oBr * sin(phi))
            profZ.add((-halfD + oBr) - oBr * cos(phi))
            profNr.add(sin(phi))
            profNz.add(-cos(phi))
        }
        // Front outer bevel -> bezel crown
        for (k in 0..outerSteps) {
            val phi = (PI * 0.5 * k / outerSteps).toFloat()
            profR.add((outerR - oBr) + oBr * cos(phi))
            profZ.add((halfD - oBr) + oBr * sin(phi))
            profNr.add(cos(phi))
            profNz.add(sin(phi))
        }
        // Inner bezel rounded lip curving down into the 3D recessed dial pocket
        for (k in 0..innerSteps) {
            val phi = (PI * 0.5 * k / innerSteps).toFloat()
            profR.add((innerR + iBr) - iBr * sin(phi))
            profZ.add((halfD - iBr) + iBr * cos(phi))
            profNr.add(-sin(phi))
            profNz.add(cos(phi))
        }
        // Recessed vertical pocket wall down below dial floor for a 100% watertight seal
        profR.add(innerR); profZ.add(dialZ - 0.004f); profNr.add(-1f); profNz.add(0f)

        val rings = profR.size
        for (r in 0 until rings) {
            for (s in 0..segs) {
                val th = (2.0 * PI * s / segs).toFloat()
                val c = cos(th)
                val sn = sin(th)
                b.addVertex(
                    profR[r] * c, profR[r] * sn, profZ[r],
                    profNr[r] * c, profNr[r] * sn, profNz[r]
                )
            }
        }
        val row = segs + 1
        for (r in 0 until rings - 1) {
            for (s in 0 until segs) {
                val a = (r * row + s).toShort()
                val c = ((r + 1) * row + s).toShort()
                b.addQuad(a, (a + 1).toShort(), (c + 1).toShort(), c)
            }
        }
        return b.build()
    }

    /**
     * Recessed 3D inner dial floor seated inside the hollow stopwatch bezel pocket.
     */
    fun buildRecessedDialDisc(radius: Float, zBase: Float, domeHeight: Float, segs: Int): MeshData {
        val b = Builder()
        val rings = 4
        val center = b.addVertex(0f, 0f, zBase + domeHeight, 0f, 0f, 1f)
        val ringStarts = IntArray(rings)
        for (r in 1..rings) {
            val frac = r.toFloat() / rings
            val rad = radius * frac
            val z = zBase + domeHeight * (1f - frac * frac)
            val slope = (2f * domeHeight * frac) / radius
            val nLen = sqrt(slope * slope + 1f)
            val nr = slope / nLen
            val nz = 1f / nLen
            ringStarts[r - 1] = b.verts.size / 8
            for (s in 0..segs) {
                val th = (2.0 * PI * s / segs).toFloat()
                val c = cos(th)
                val sn = sin(th)
                b.addVertex(rad * c, rad * sn, z, nr * c, nr * sn, nz)
            }
        }
        val firstStart = ringStarts[0]
        for (s in 0 until segs) {
            b.addTri(center, (firstStart + s).toShort(), (firstStart + s + 1).toShort())
        }
        for (r in 0 until rings - 1) {
            val s0 = ringStarts[r]
            val s1 = ringStarts[r + 1]
            for (s in 0 until segs) {
                b.addQuad(
                    (s0 + s).toShort(),
                    (s1 + s).toShort(),
                    (s1 + s + 1).toShort(),
                    (s0 + s + 1).toShort()
                )
            }
        }
        return b.build()
    }

    /**
     * True 3D beveled capsule clock hand extruded proud of the recessed dial face along [angleDeg].
     */
    fun build3dClockHand(
        angleDeg: Float,
        startDist: Float,
        endDist: Float,
        halfWidth: Float,
        zBase: Float,
        height: Float,
        bevelR: Float
    ): MeshData {
        val b = Builder()
        val br = min(bevelR, min(halfWidth * 0.72f, height * 0.72f))
        val rad = Math.toRadians(angleDeg.toDouble()).toFloat()
        val ca = cos(rad)
        val sa = sin(rad)

        val contourX = ArrayList<Float>(40)
        val contourY = ArrayList<Float>(40)
        val capSteps = 12

        fun addLocalUv(u: Float, v: Float) {
            contourX.add(u * ca - v * sa)
            contourY.add(u * sa + v * ca)
        }

        // CCW stadium contour: end semicircle (-90° -> +90°) then start semicircle (+90° -> +270°)
        for (s in 0..capSteps) {
            val th = (-PI * 0.5 + PI * s / capSteps).toFloat()
            addLocalUv(endDist + halfWidth * cos(th), halfWidth * sin(th))
        }
        for (s in 0..capSteps) {
            val th = (PI * 0.5 + PI * s / capSteps).toFloat()
            addLocalUv(startDist + halfWidth * cos(th), halfWidth * sin(th))
        }

        val nPts = contourX.size
        val nxArr = FloatArray(nPts)
        val nyArr = FloatArray(nPts)
        for (i in 0 until nPts) {
            val prev = (i - 1 + nPts) % nPts
            val next = (i + 1) % nPts
            val tx = contourX[next] - contourX[prev]
            val ty = contourY[next] - contourY[prev]
            val len = sqrt(tx * tx + ty * ty).coerceAtLeast(1e-5f)
            nxArr[i] = ty / len
            nyArr[i] = -tx / len
        }

        val bevelSteps = 4
        val ringCount = 1 + (bevelSteps + 1)
        val ringZ = FloatArray(ringCount)
        val ringInset = FloatArray(ringCount)
        val ringNz = FloatArray(ringCount)
        val ringXy = FloatArray(ringCount)

        // Base ring flush on recessed dial
        ringZ[0] = zBase
        ringInset[0] = 0f
        ringNz[0] = 0f
        ringXy[0] = 1f

        // Top rounded bevel rings
        val zTop = zBase + height
        for (k in 0..bevelSteps) {
            val phi = (PI * 0.5 * k / bevelSteps).toFloat()
            ringZ[k + 1] = (zTop - br) + br * sin(phi)
            ringInset[k + 1] = br * (1f - cos(phi))
            ringNz[k + 1] = sin(phi)
            ringXy[k + 1] = cos(phi)
        }

        val ringStart = IntArray(ringCount)
        for (r in 0 until ringCount) {
            ringStart[r] = b.verts.size / 8
            val z = ringZ[r]
            val inset = ringInset[r]
            val nz = ringNz[r]
            val xyS = ringXy[r]
            for (i in 0 until nPts) {
                val px = contourX[i] - nxArr[i] * inset
                val py = contourY[i] - nyArr[i] * inset
                val nx = nxArr[i] * xyS
                val ny = nyArr[i] * xyS
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                b.addVertex(px, py, z, nx / len, ny / len, nz / len)
            }
        }
        for (r in 0 until ringCount - 1) {
            val s0 = ringStart[r]
            val s1 = ringStart[r + 1]
            for (i in 0 until nPts) {
                val next = (i + 1) % nPts
                b.addQuad(
                    (s0 + i).toShort(),
                    (s0 + next).toShort(),
                    (s1 + next).toShort(),
                    (s1 + i).toShort()
                )
            }
        }

        // Watertight flat front cap on top of 3D hand
        val midU = (startDist + endDist) * 0.5f
        val frontCenter = b.addVertex(midU * ca, midU * sa, zTop, 0f, 0f, 1f)
        val frontStart = b.verts.size / 8
        for (i in 0 until nPts) {
            b.addVertex(contourX[i] - nxArr[i] * br, contourY[i] - nyArr[i] * br, zTop, 0f, 0f, 1f)
        }
        for (i in 0 until nPts) {
            val next = (i + 1) % nPts
            b.addTri(frontCenter, (frontStart + i).toShort(), (frontStart + next).toShort())
        }

        return b.build()
    }

    /**
     * Sculpted 3D ellipsoidal dome cap for the stopwatch center hand pivot.
     */
    fun build3dPivotDome(radius: Float, zBase: Float, height: Float, slices: Int, stacks: Int): MeshData {
        val b = Builder()
        for (st in 0..stacks) {
            val phi = (PI * 0.5 * st / stacks).toFloat()
            val sinP = sin(phi)
            val cosP = cos(phi)
            val r = radius * cosP
            val z = zBase + height * sinP
            for (sl in 0..slices) {
                val th = (2.0 * PI * sl / slices).toFloat()
                val c = cos(th)
                val sn = sin(th)
                val nx = cosP * c / radius
                val ny = cosP * sn / radius
                val nz = sinP / height
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                b.addVertex(r * c, r * sn, z, nx / len, ny / len, nz / len)
            }
        }
        val row = slices + 1
        for (st in 0 until stacks) {
            for (sl in 0 until slices) {
                val a = (st * row + sl).toShort()
                val c = ((st + 1) * row + sl).toShort()
                b.addQuad(a, (a + 1).toShort(), (c + 1).toShort(), c)
            }
        }
        return b.build()
    }

    /**
     * Smooth 3D capsule oriented horizontally along X (for the stopwatch top pusher button).
     */
    fun buildHorizontalCapsule(halfSpan: Float, radius: Float, segs: Int): MeshData {
        val b = Builder()
        val cylHalf = max(0.001f, halfSpan - radius)
        val stacks = 6
        val profX = ArrayList<Float>()
        val profR = ArrayList<Float>()
        val profNx = ArrayList<Float>()
        val profNr = ArrayList<Float>()

        for (k in 0..stacks) {
            val phi = (PI * 0.5 * k / stacks).toFloat()
            profX.add(-cylHalf - radius * cos(phi))
            profR.add(radius * sin(phi))
            profNx.add(-cos(phi))
            profNr.add(sin(phi))
        }
        for (k in 0..stacks) {
            val phi = (PI * 0.5 * k / stacks).toFloat()
            profX.add(cylHalf + radius * sin(phi))
            profR.add(radius * cos(phi))
            profNx.add(sin(phi))
            profNr.add(cos(phi))
        }

        val rings = profX.size
        for (r in 0 until rings) {
            for (s in 0..segs) {
                val th = (2.0 * PI * s / segs).toFloat()
                val c = cos(th)
                val sn = sin(th)
                b.addVertex(
                    profX[r], profR[r] * c, profR[r] * sn,
                    profNx[r], profNr[r] * c, profNr[r] * sn
                )
            }
        }
        val row = segs + 1
        for (r in 0 until rings - 1) {
            for (s in 0 until segs) {
                val a = (r * row + s).toShort()
                val c = ((r + 1) * row + s).toShort()
                b.addQuad(a, (a + 1).toShort(), (c + 1).toShort(), c)
            }
        }
        return b.build()
    }

    /**
     * Smooth beveled 3D rounded rectangular tab for the stopwatch 2 o'clock side pusher,
     * matching drawExactStopwatchClock's rounded side tab silhouette.
     */
    fun buildBeveledRoundedTab(
        halfW: Float,
        halfH: Float,
        halfD: Float,
        cornerR: Float,
        bevelR: Float
    ): MeshData {
        val b = Builder()
        val cr = min(cornerR, min(halfW * 0.85f, halfH * 0.85f))
        val br = min(bevelR, min(halfD * 0.8f, cr * 0.7f))

        val contourX = ArrayList<Float>(64)
        val contourY = ArrayList<Float>(64)
        val cornerSteps = 8
        val cx = halfW - cr
        val cy = halfH - cr

        // CCW perimeter: top-right -> top-left -> bottom-left -> bottom-right
        for (s in 0..cornerSteps) {
            val th = (0.0 + PI * 0.5 * s / cornerSteps).toFloat()
            contourX.add(cx + cr * cos(th)); contourY.add(cy + cr * sin(th))
        }
        for (s in 0..cornerSteps) {
            val th = (PI * 0.5 + PI * 0.5 * s / cornerSteps).toFloat()
            contourX.add(-cx + cr * cos(th)); contourY.add(cy + cr * sin(th))
        }
        for (s in 0..cornerSteps) {
            val th = (PI + PI * 0.5 * s / cornerSteps).toFloat()
            contourX.add(-cx + cr * cos(th)); contourY.add(-cy + cr * sin(th))
        }
        for (s in 0..cornerSteps) {
            val th = (PI * 1.5 + PI * 0.5 * s / cornerSteps).toFloat()
            contourX.add(cx + cr * cos(th)); contourY.add(-cy + cr * sin(th))
        }

        val nPts = contourX.size
        val nxArr = FloatArray(nPts)
        val nyArr = FloatArray(nPts)
        for (i in 0 until nPts) {
            val prev = (i - 1 + nPts) % nPts
            val next = (i + 1) % nPts
            val tx = contourX[next] - contourX[prev]
            val ty = contourY[next] - contourY[prev]
            val len = sqrt(tx * tx + ty * ty).coerceAtLeast(1e-5f)
            nxArr[i] = ty / len
            nyArr[i] = -tx / len
        }

        val bevelSteps = 4
        val ringCount = (bevelSteps + 1) * 2
        val ringZ = FloatArray(ringCount)
        val ringInset = FloatArray(ringCount)
        val ringNz = FloatArray(ringCount)
        val ringXy = FloatArray(ringCount)

        var rIdx = 0
        for (k in 0..bevelSteps) {
            val phi = (PI * 0.5 * k / bevelSteps).toFloat()
            ringZ[rIdx] = -halfD + br * (1f - cos(phi))
            ringInset[rIdx] = br * (1f - sin(phi))
            ringNz[rIdx] = -cos(phi)
            ringXy[rIdx] = sin(phi)
            rIdx++
        }
        for (k in 0..bevelSteps) {
            val phi = (PI * 0.5 * k / bevelSteps).toFloat()
            ringZ[rIdx] = (halfD - br) + br * sin(phi)
            ringInset[rIdx] = br * (1f - cos(phi))
            ringNz[rIdx] = sin(phi)
            ringXy[rIdx] = cos(phi)
            rIdx++
        }

        val ringStart = IntArray(ringCount)
        for (r in 0 until ringCount) {
            ringStart[r] = b.verts.size / 8
            val z = ringZ[r]
            val inset = ringInset[r]
            val nz = ringNz[r]
            val xyS = ringXy[r]
            for (i in 0 until nPts) {
                val px = contourX[i] - nxArr[i] * inset
                val py = contourY[i] - nyArr[i] * inset
                val nx = nxArr[i] * xyS
                val ny = nyArr[i] * xyS
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                b.addVertex(px, py, z, nx / len, ny / len, nz / len)
            }
        }
        for (r in 0 until ringCount - 1) {
            val s0 = ringStart[r]
            val s1 = ringStart[r + 1]
            for (i in 0 until nPts) {
                val next = (i + 1) % nPts
                b.addQuad(
                    (s0 + i).toShort(),
                    (s0 + next).toShort(),
                    (s1 + next).toShort(),
                    (s1 + i).toShort()
                )
            }
        }

        val backCenter = b.addVertex(0f, 0f, -halfD, 0f, 0f, -1f)
        val backStart = b.verts.size / 8
        for (i in 0 until nPts) {
            b.addVertex(contourX[i] - nxArr[i] * br, contourY[i] - nyArr[i] * br, -halfD, 0f, 0f, -1f)
        }
        for (i in 0 until nPts) {
            val next = (i + 1) % nPts
            b.addTri(backCenter, (backStart + next).toShort(), (backStart + i).toShort())
        }

        val frontCenter = b.addVertex(0f, 0f, halfD, 0f, 0f, 1f)
        val frontStart = b.verts.size / 8
        for (i in 0 until nPts) {
            b.addVertex(contourX[i] - nxArr[i] * br, contourY[i] - nyArr[i] * br, halfD, 0f, 0f, 1f)
        }
        for (i in 0 until nPts) {
            val next = (i + 1) % nPts
            b.addTri(frontCenter, (frontStart + i).toShort(), (frontStart + next).toShort())
        }

        return b.build()
    }

    /**
     * Builds a smooth-beveled 3D extruded clay cloud/scallop badge with UV-mapped front face
     * for crisp 512x512 vector icon compositing.
     */
    fun buildBeveledStarBadge(
        halfDepth: Float,
        bevelR: Float,
        uvRadius: Float,
        samples: Int,
        radiusAt: (Float) -> Float
    ): MeshData {
        val b = Builder()
        val br = min(bevelR, halfDepth * 0.85f)

        val baseX = FloatArray(samples)
        val baseY = FloatArray(samples)
        val baseNx = FloatArray(samples)
        val baseNy = FloatArray(samples)

        for (i in 0 until samples) {
            val th = (2.0 * PI * i / samples).toFloat()
            val r = radiusAt(th)
            baseX[i] = r * cos(th)
            baseY[i] = r * sin(th)
        }
        for (i in 0 until samples) {
            val prev = (i - 1 + samples) % samples
            val next = (i + 1) % samples
            // CCW contour: outward normal is (+Ty, -Tx)
            val tx = baseX[next] - baseX[prev]
            val ty = baseY[next] - baseY[prev]
            val len = sqrt(tx * tx + ty * ty).coerceAtLeast(1e-5f)
            baseNx[i] = ty / len
            baseNy[i] = -tx / len
        }

        val bevelSteps = 5
        val ringCount = (bevelSteps + 1) * 2
        val ringZ = FloatArray(ringCount)
        val ringInset = FloatArray(ringCount)
        val ringNz = FloatArray(ringCount)
        val ringXy = FloatArray(ringCount)

        var rIdx = 0
        for (k in 0..bevelSteps) {
            val phi = (PI * 0.5 * k / bevelSteps).toFloat()
            ringZ[rIdx] = -halfDepth + br * (1f - cos(phi))
            ringInset[rIdx] = br * (1f - sin(phi))
            ringNz[rIdx] = -cos(phi)
            ringXy[rIdx] = sin(phi)
            rIdx++
        }
        for (k in 0..bevelSteps) {
            val phi = (PI * 0.5 * k / bevelSteps).toFloat()
            ringZ[rIdx] = (halfDepth - br) + br * sin(phi)
            ringInset[rIdx] = br * (1f - cos(phi))
            ringNz[rIdx] = sin(phi)
            ringXy[rIdx] = cos(phi)
            rIdx++
        }

        val ringStart = IntArray(ringCount)
        for (r in 0 until ringCount) {
            ringStart[r] = b.verts.size / 8
            val z = ringZ[r]
            val inset = ringInset[r]
            val nz = ringNz[r]
            val xyS = ringXy[r]
            for (i in 0 until samples) {
                val px = baseX[i] - baseNx[i] * inset
                val py = baseY[i] - baseNy[i] * inset
                val nx = baseNx[i] * xyS
                val ny = baseNy[i] * xyS
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                b.addVertex(px, py, z, nx / len, ny / len, nz / len)
            }
        }
        for (r in 0 until ringCount - 1) {
            val s0 = ringStart[r]
            val s1 = ringStart[r + 1]
            for (i in 0 until samples) {
                val next = (i + 1) % samples
                b.addQuad(
                    (s0 + i).toShort(),
                    (s0 + next).toShort(),
                    (s1 + next).toShort(),
                    (s1 + i).toShort()
                )
            }
        }

        // Back flat cap
        val backCenter = b.addVertex(0f, 0f, -halfDepth, 0f, 0f, -1f)
        val backRingStart = b.verts.size / 8
        for (i in 0 until samples) {
            b.addVertex(baseX[i] - baseNx[i] * br, baseY[i] - baseNy[i] * br, -halfDepth, 0f, 0f, -1f)
        }
        for (i in 0 until samples) {
            val next = (i + 1) % samples
            b.addTri(backCenter, (backRingStart + next).toShort(), (backRingStart + i).toShort())
        }

        // Front UV-mapped cap for crisp vector icon rendering
        val frontCenter = b.addVertex(0f, 0f, halfDepth, 0f, 0f, 1f, 0.5f, 0.5f)
        val frontRingStart = b.verts.size / 8
        val invUvDiameter = 0.5f / uvRadius
        for (i in 0 until samples) {
            val px = baseX[i] - baseNx[i] * br
            val py = baseY[i] - baseNy[i] * br
            val u = 0.5f + px * invUvDiameter
            val v = 0.5f - py * invUvDiameter
            b.addVertex(px, py, halfDepth, 0f, 0f, 1f, u, v)
        }
        for (i in 0 until samples) {
            val next = (i + 1) % samples
            b.addTri(frontCenter, (frontRingStart + i).toShort(), (frontRingStart + next).toShort())
        }

        return b.build()
    }

    /**
     * Transparent shadow-catcher floor plane strictly behind the drawer's back edge stretching long backwards.
     */
    fun buildBackCastShadowQuad(): MeshData {
        val b = Builder()
        val y = -SceneDims.HALF_H
        val wNear = SceneDims.HALF_W * 1.56f
        val zNear = -SceneDims.HALF_D + 0.045f
        val zFar = -SceneDims.HALF_D - SceneDims.SHADOW_LENGTH

        val v0 = b.addVertex(-wNear, y, zNear, 0f, 1f, 0f, -1f, 0f)
        val v1 = b.addVertex(wNear, y, zNear, 0f, 1f, 0f, 1f, 0f)
        val v2 = b.addVertex(wNear, y, zFar, 0f, 1f, 0f, 1f, 1f)
        val v3 = b.addVertex(-wNear, y, zFar, 0f, 1f, 0f, -1f, 1f)
        b.addQuad(v0, v1, v2, v3)
        return b.build()
    }

    /**
     * Depth-only invisible occlusion mask tucked strictly inside the drawer's 4 solid corner legs and at or above
     * the floor plane (y >= -halfH), blocking any shadow pixels inside all 4 arch openings (front, back, left, right)
     * or under the cabinet stand without ever protruding outside the feet to cut into the back-cast shadow.
     */
    fun buildUnderStandExclusionCurtain(): MeshData {
        val b = Builder()
        val hw = SceneDims.HALF_W
        val hh = SceneDims.HALF_H
        val hd = SceneDims.HALF_D
        val archMaskHalfW = SceneDims.ARCH_HALF_W + 0.10f
        val footInsetW = hw - SceneDims.FOOT_R * 0.95f
        val sideMaskHalfZ = SceneDims.SIDE_ARCH_HALF_Z + 0.06f
        val sideMaskX = hw - 0.035f
        val topY = SceneDims.ARCH_APEX_Y + 0.04f
        val sideTopY = -hh + SceneDims.SIDE_ARCH_H + 0.04f
        val floorY = -hh

        // Front arch-tunnel closure (strictly inside the solid feet, strictly above floorY)
        val f0 = b.addVertex(-archMaskHalfW, topY, hd - 0.02f, 0f, 0f, 1f)
        val f1 = b.addVertex(archMaskHalfW, topY, hd - 0.02f, 0f, 0f, 1f)
        val f2 = b.addVertex(archMaskHalfW, floorY, hd - 0.02f, 0f, 0f, 1f)
        val f3 = b.addVertex(-archMaskHalfW, floorY, hd - 0.02f, 0f, 0f, 1f)
        b.addQuad(f0, f1, f2, f3)

        // Back arch-tunnel closure (strictly inside the solid feet, strictly above floorY)
        val b0 = b.addVertex(-archMaskHalfW, topY, -hd + 0.05f, 0f, 0f, -1f)
        val b1 = b.addVertex(archMaskHalfW, topY, -hd + 0.05f, 0f, 0f, -1f)
        val b2 = b.addVertex(archMaskHalfW, floorY, -hd + 0.05f, 0f, 0f, -1f)
        val b3 = b.addVertex(-archMaskHalfW, floorY, -hd + 0.05f, 0f, 0f, -1f)
        b.addQuad(b0, b1, b2, b3)

        // Right side-arch closure (tucked inside the solid front-right and back-right legs)
        val r0 = b.addVertex(sideMaskX, sideTopY, sideMaskHalfZ, 1f, 0f, 0f)
        val r1 = b.addVertex(sideMaskX, sideTopY, -sideMaskHalfZ, 1f, 0f, 0f)
        val r2 = b.addVertex(sideMaskX, floorY, -sideMaskHalfZ, 1f, 0f, 0f)
        val r3 = b.addVertex(sideMaskX, floorY, sideMaskHalfZ, 1f, 0f, 0f)
        b.addQuad(r0, r1, r2, r3)

        // Left side-arch closure (tucked inside the solid front-left and back-left legs)
        val l0 = b.addVertex(-sideMaskX, sideTopY, -sideMaskHalfZ, -1f, 0f, 0f)
        val l1 = b.addVertex(-sideMaskX, sideTopY, sideMaskHalfZ, -1f, 0f, 0f)
        val l2 = b.addVertex(-sideMaskX, floorY, sideMaskHalfZ, -1f, 0f, 0f)
        val l3 = b.addVertex(-sideMaskX, floorY, -sideMaskHalfZ, -1f, 0f, 0f)
        b.addQuad(l0, l1, l2, l3)

        // Horizontal floor cap directly underneath the drawer stand footprint (never below floorY)
        val u0 = b.addVertex(-footInsetW, floorY + 0.005f, hd - 0.02f, 0f, 1f, 0f)
        val u1 = b.addVertex(footInsetW, floorY + 0.005f, hd - 0.02f, 0f, 1f, 0f)
        val u2 = b.addVertex(footInsetW, floorY + 0.005f, -hd + 0.05f, 0f, 1f, 0f)
        val u3 = b.addVertex(-footInsetW, floorY + 0.005f, -hd + 0.05f, 0f, 1f, 0f)
        b.addQuad(u0, u1, u2, u3)

        return b.build()
    }
}

/**
 * Generates crisp 512x512 mipmapped procedural CanvasTextures for the 3 matte clay badge icons
 * (Key, Folder, Crossed Wrench & Hammer).
 */
private object Drawer3dTextureFactory {
    private const val TEX_SIZE = 256

    fun createKeyIconBitmap(pal: Drawer3dPalette): Bitmap {
        val bmp = Bitmap.createBitmap(TEX_SIZE, TEX_SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = TEX_SIZE * 0.5f
        val cy = TEX_SIZE * 0.5f
        val scale = TEX_SIZE * 0.5f * 0.068f

        c.save()
        c.translate(cx - TEX_SIZE * 0.01f, cy)
        c.scale(scale, scale)

        val keyPath = AndroidPath().apply {
            moveTo(-0.16f, -1.05f)
            lineTo(7.5f, -1.05f)
            quadTo(7.9f, -1.05f, 7.9f, -0.6f)
            lineTo(7.9f, 2.0f)
            quadTo(7.9f, 2.3f, 7.5f, 2.3f)
            lineTo(6.4f, 2.3f)
            lineTo(6.4f, 1.05f)
            lineTo(5.2f, 1.05f)
            lineTo(5.2f, 2.9f)
            quadTo(5.2f, 3.2f, 4.8f, 3.2f)
            lineTo(4.0f, 3.2f)
            quadTo(3.6f, 3.2f, 3.6f, 2.9f)
            lineTo(3.6f, 1.05f)
            lineTo(-0.16f, 1.05f)
            arcTo(RectF(-7.2f, -3.6f, 0.0f, 3.6f), 17f, 326f, false)
            close()
        }

        // Subtle stamped clay highlight on bottom rim
        val embossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.argb(if (pal.isDark) 42 else 58, 255, 255, 255)
            style = Paint.Style.FILL
        }
        c.save()
        c.translate(0f, 0.42f)
        c.drawPath(keyPath, embossPaint)
        c.restore()

        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.badgeIconColor.toArgb()
            style = Paint.Style.FILL
        }
        c.drawPath(keyPath, iconPaint)

        // Punch out circular keyhole cleanly to transparent so PBR clay surface shows through
        val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            style = Paint.Style.FILL
        }
        c.drawCircle(-3.6f, 0f, 1.55f, holePaint)
        c.restore()
        return bmp
    }

    fun createFolderIconBitmap(pal: Drawer3dPalette): Bitmap {
        val bmp = Bitmap.createBitmap(TEX_SIZE, TEX_SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = TEX_SIZE * 0.5f
        val cy = TEX_SIZE * 0.5f
        val scale = TEX_SIZE * 0.5f * (SceneDims.BADGE_SCALLOP_MIN / SceneDims.BADGE_SCALLOP_MAX) * 0.072f

        c.save()
        c.translate(cx, cy)
        c.scale(scale, scale)

        val folderPath = AndroidPath().apply {
            moveTo(-7f, -4.5f)
            lineTo(-3f, -4.5f)
            lineTo(-1.5f, -2.5f)
            lineTo(7f, -2.5f)
            quadTo(8f, -2.5f, 8f, -1.5f)
            lineTo(8f, 4.8f)
            quadTo(8f, 5.8f, 7f, 5.8f)
            lineTo(-7f, 5.8f)
            quadTo(-8f, 5.8f, -8f, 4.8f)
            lineTo(-8f, -3.5f)
            quadTo(-8f, -4.5f, -7f, -4.5f)
            close()
        }

        val embossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.argb(if (pal.isDark) 42 else 58, 255, 255, 255)
            style = Paint.Style.FILL
        }
        c.save()
        c.translate(0f, 0.42f)
        c.drawPath(folderPath, embossPaint)
        c.restore()

        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.badgeIconColor.toArgb()
            style = Paint.Style.FILL
        }
        c.drawPath(folderPath, iconPaint)
        c.restore()
        return bmp
    }

    fun createToolsIconBitmap(pal: Drawer3dPalette): Bitmap {
        val bmp = Bitmap.createBitmap(TEX_SIZE, TEX_SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = TEX_SIZE * 0.5f
        val cy = TEX_SIZE * 0.5f
        val scale = TEX_SIZE * 0.5f * (SceneDims.BADGE_SCALLOP_MIN / SceneDims.BADGE_SCALLOP_MAX) * 0.070f

        c.save()
        c.translate(cx, cy)
        c.scale(scale, scale)

        val wrenchHead = AndroidPath().apply {
            moveTo(-3.2f, -3.8f)
            lineTo(-3.2f, -7.0f)
            quadTo(-3.2f, -8.2f, -2.0f, -8.2f)
            lineTo(-1.3f, -8.2f)
            lineTo(-1.3f, -5.6f)
            quadTo(0f, -4.8f, 1.3f, -5.6f)
            lineTo(1.3f, -8.2f)
            lineTo(2.0f, -8.2f)
            quadTo(3.2f, -8.2f, 3.2f, -7.0f)
            lineTo(3.2f, -3.8f)
            close()
        }
        val hammerHead = AndroidPath().apply {
            moveTo(4.6f, -4.5f)
            lineTo(4.6f, -7.5f)
            lineTo(1.2f, -7.5f)
            quadTo(-2.5f, -8.0f, -5.2f, -5.0f)
            quadTo(-2.8f, -5.8f, -1.2f, -4.5f)
            lineTo(4.6f, -4.5f)
            close()
        }

        fun drawToolPair(fillColor: Int) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fillColor
                style = Paint.Style.FILL
            }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fillColor
                style = Paint.Style.STROKE
                strokeWidth = 2.4f
                strokeCap = Paint.Cap.ROUND
            }
            c.save()
            c.rotate(45f)
            c.drawLine(0f, -2.2f, 0f, 8.5f, strokePaint)
            c.drawPath(wrenchHead, fillPaint)
            c.restore()

            c.save()
            c.rotate(-45f)
            c.drawLine(0f, -2.2f, 0f, 8.5f, strokePaint)
            c.drawPath(hammerHead, fillPaint)
            c.restore()
        }

        c.save()
        c.translate(0f, 0.42f)
        drawToolPair(AndroidColor.argb(if (pal.isDark) 42 else 58, 255, 255, 255))
        c.restore()

        drawToolPair(pal.badgeIconColor.toArgb())
        c.restore()
        return bmp
    }
}
