package com.meyouww.core.designsystem.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.util.Log
import com.meyouww.core.designsystem.R
import java.util.concurrent.atomic.AtomicBoolean

/** How far to turn the 3D sky down, from how long its pictures take. Kept apart from Android so it is easy to test. */
internal class SkyPace(var level: Int = 3) {
    private var usual = -1f
    private var count = 0

    /**
     * A picture took [ms]. True when the next ones should be lighter ([level] is one lower), or not drawn at
     * all ([level] is -1): the app's own scrolling shares the same chip and comes first.
     */
    fun took(ms: Float): Boolean {
        // The first few include the phone getting ready.
        if (++count <= WARM_UP) return false
        usual = if (usual < 0f) ms else usual + (ms - usual) * 0.08f
        if (count < WARM_UP + ENOUGH || usual <= (if (level > 0) COMFORTABLE_MS else MOST_MS)) return false
        level--
        usual = -1f
        count = 0
        return true
    }

    private companion object {
        const val WARM_UP = 6
        const val ENOUGH = 48
        // The chip runs slowly while it has little to do, so a comfortable time is longer than it could be.
        const val COMFORTABLE_MS = 18f
        const val MOST_MS = 30f
    }
}

/** What this phone manages, remembered between starts so it needn't be found out again. An app update starts fresh. */
internal class SkyMemory(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("sky_scene", Context.MODE_PRIVATE)

    init {
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        if (prefs.getLong("version", -1L) != version) prefs.edit().clear().putLong("version", version).apply()
    }

    /** 3 to 0, or -1 for the flat sky. */
    var level: Int
        get() = prefs.getInt("level", 3)
        set(v) = prefs.edit().putInt("level", v).apply()

    /**
     * Counts a start before the graphics driver is asked for anything. A driver that takes the whole app down
     * leaves the count standing; after two of those the flat sky is used, and the app always opens.
     */
    fun starting(): Boolean {
        val tries = prefs.getInt("tries", 0)
        if (tries >= 2) return false
        prefs.edit().putInt("tries", tries + 1).commit()
        return true
    }

    fun started() = prefs.edit().putInt("tries", 0).apply()
}

/** The graphics chip was reset under us. The flat sky takes over until the next start. */
private class SkyLostException : Exception("the graphics chip was reset")

/** Draws the 3D sky on a thread of its own. [ready] and [failed] are called on the main thread. */
internal class SkyRenderer(
    context: Context,
    private val forced: Boolean,
    private val ready: () -> Unit,
    private val failed: () -> Unit,
) {
    private val app = context.applicationContext
    private val memory = SkyMemory(app)
    private val thread = HandlerThread("sky", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val gl = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())
    private val busy = AtomicBoolean(false)
    private val pace = SkyPace(if (forced) 3 else memory.level.coerceIn(0, 3))

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var surface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var scene: SkyScene? = null
    private var drawn = 0
    @Volatile private var dead = false

    /** Whether shadows are being drawn, so their picture is worth painting. */
    @Volatile var shadows = pace.level > 0
        private set

    /** False while a picture is being drawn. */
    val idle: Boolean get() = !dead && !busy.get()

    fun start(texture: SurfaceTexture) {
        gl.post {
            guarded {
                if (!forced && !memory.starting()) throw SkySceneException("the last starts ended early")
                open(texture)
                val name = GLES30.glGetString(GLES30.GL_RENDERER).orEmpty()
                if (!forced && SOFTWARE.containsMatchIn(name)) throw SkySceneException("drawn by the processor: $name")
                val text = app.resources.openRawResource(R.raw.sky_shaders).bufferedReader().use { it.readText() }
                scene = SkyScene(parseShaders(text)).also { it.level = pace.level }
            }
        }
    }

    /** Draws [frame], unless the last one isn't done yet. [mask]: what is in the light's way, when that changed. */
    fun draw(frame: SkyFrame, mask: Bitmap?): Boolean {
        if (dead || !busy.compareAndSet(false, true)) return false
        val sent = gl.post {
            guarded { picture(frame, mask) }
            busy.set(false)
        }
        if (!sent) busy.set(false)
        return sent
    }

    private fun picture(frame: SkyFrame, mask: Bitmap?) {
        val scene = scene ?: return
        val size = IntArray(2)
        EGL14.eglQuerySurface(display, surface, EGL14.EGL_WIDTH, size, 0)
        EGL14.eglQuerySurface(display, surface, EGL14.EGL_HEIGHT, size, 1)
        if (size[0] < 8 || size[1] < 8) return
        val began = System.nanoTime()
        if (mask != null) scene.occluders(mask)
        scene.draw(frame, size[0], size[1])
        val fence = GLES30.glFenceSync(GLES30.GL_SYNC_GPU_COMMANDS_COMPLETE, 0)
        if (!EGL14.eglSwapBuffers(display, surface)) {
            // The surface went away (the app is closing or turning round): nothing is wrong with the phone.
            if (EGL14.eglGetError() == EGL14.EGL_CONTEXT_LOST) throw SkyLostException()
            GLES30.glDeleteSync(fence)
            return
        }
        // Waits until the graphics chip is really done, to know how long that takes.
        GLES30.glClientWaitSync(fence, GLES30.GL_SYNC_FLUSH_COMMANDS_BIT, 400_000_000L)
        GLES30.glDeleteSync(fence)
        if (++drawn == 1) {
            Log.i("SkyScene", "Drawing the garden " + scene.how)
            main.post(ready)
        }
        if (drawn == 3 && !forced) memory.started()
        if (!forced && pace.took((System.nanoTime() - began) / 1_000_000f)) {
            memory.level = pace.level
            if (pace.level < 0) throw SkySceneException("too slow on this phone")
            scene.level = pace.level
            shadows = pace.level > 0
        }
    }

    /** Ends everything. The [texture]'s owner may let go of it when [done] is called. */
    fun stop(done: () -> Unit) {
        val sent = gl.post {
            if (!forced && drawn in 1..2) memory.started()
            close()
            done()
            thread.quitSafely()
        }
        if (!sent) done()
    }

    private fun guarded(work: () -> Unit) {
        if (dead) return
        try {
            work()
        } catch (e: Exception) {
            dead = true
            Log.w("SkyScene", "The flat sky it is: ${e.message}")
            // This phone answered properly, it just can't draw this. No need to ask it again every time.
            if (!forced && e !is SkyLostException) {
                memory.started()
                memory.level = -1
            }
            close()
            main.post(failed)
        }
    }

    private fun open(texture: SurfaceTexture) {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        if (display == EGL14.EGL_NO_DISPLAY || !EGL14.eglInitialize(display, version, 0, version, 1)) throw SkySceneException("no display")
        val wanted = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, 0x40, // OpenGL ES 3
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        if (!EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, count, 0) || count[0] == 0) throw SkySceneException("no OpenGL ES 3")
        context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        if (context == EGL14.EGL_NO_CONTEXT) throw SkySceneException("no context")
        surface = EGL14.eglCreateWindowSurface(display, configs[0], texture, intArrayOf(EGL14.EGL_NONE), 0)
        if (surface == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(display, surface, surface, context)) throw SkySceneException("no surface")
        // Never wait for the screen here: the app's own drawing decides when a picture is shown.
        EGL14.eglSwapInterval(display, 0)
    }

    private fun close() {
        scene = null
        if (display == EGL14.EGL_NO_DISPLAY) return
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
        if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
        // The display is shared with the rest of the app, so it is not terminated.
        EGL14.eglReleaseThread()
        surface = EGL14.EGL_NO_SURFACE
        context = EGL14.EGL_NO_CONTEXT
        display = EGL14.EGL_NO_DISPLAY
    }

    private companion object {
        /** Emulators and phones without a working graphics chip: the flat sky is kinder to them. */
        val SOFTWARE = Regex("swiftshader|llvmpipe|softpipe|software|android emulator", RegexOption.IGNORE_CASE)
    }
}
