package de.foxps1.app

import android.graphics.Bitmap
import android.graphics.RectF
import android.view.SurfaceView
import com.swordfish.libretrodroid.ShaderConfig
import com.swordfish.libretrodroid.Variable
import com.swordfish.libretrodroid.session.InitialState
import com.swordfish.libretrodroid.session.LibretroDroidSession
import com.swordfish.libretrodroid.session.SessionConfig
import com.swordfish.libretrodroid.session.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Duenne Bruecke zwischen der Java-Oberflaeche und der Emulator-Bibliothek. */
object Emu {
    interface Rumble { fun on(strength: Float) }

    private var scope: CoroutineScope? = null

    @JvmStatic
    fun create(
        core: String, game: String, system: String, saves: String,
        keys: Array<String>, values: Array<String>, filter: String, es3: Boolean, refresh: Float,
        sram: ByteArray?, state: ByteArray?, disk: Int, rumble: Rumble
    ) {
        val shader: ShaderConfig = when (filter) {
            "crt" -> ShaderConfig.CRT
            "scharf" -> ShaderConfig.Sharp
            "glatt" -> ShaderConfig.CUT2()
            else -> ShaderConfig.Default
        }
        LibretroDroidSession.create(
            SessionConfig(
                coreFilePath = core,
                game = SessionConfig.GameSource.Path(game),
                systemDirectory = system,
                savesDirectory = saves,
                variables = Array(keys.size) { Variable(keys[it], values[it]) },
                shader = shader,
                glesVersion = if (es3) SessionConfig.GlesVersion.GLES_3 else SessionConfig.GlesVersion.GLES_2,
                refreshRate = refresh
            ),
            sram,
            state?.let { InitialState(it, disk) }
        )
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = s
        s.launch {
            LibretroDroidSession.rumbleEvents.collect { rumble.on(maxOf(it.strengthWeak, it.strengthStrong)) }
        }
    }

    /** "init", "ready", "closed" oder "error:<Code>" */
    @JvmStatic
    fun status(): String = when (val s = LibretroDroidSession.state.value) {
        is SessionState.Ready -> "ready"
        is SessionState.Failed -> "error:" + (s.error.message ?: s.error.toString())
        is SessionState.Closed -> "closed"
        else -> "init"
    }

    @JvmStatic fun attach(v: SurfaceView) = LibretroDroidSession.attach(v)
    @JvmStatic fun start() = LibretroDroidSession.start()
    @JvmStatic fun stop() = LibretroDroidSession.stop()

    @JvmStatic
    fun destroy() {
        scope?.cancel()
        scope = null
        LibretroDroidSession.detach()
        LibretroDroidSession.destroy()
    }

    @JvmStatic fun key(action: Int, code: Int, port: Int) = LibretroDroidSession.sendKeyEvent(action, code, port)
    @JvmStatic fun stick(right: Boolean, x: Float, y: Float, port: Int) = LibretroDroidSession.sendMotionEvent(
        if (right) LibretroDroidSession.MOTION_SOURCE_ANALOG_RIGHT else LibretroDroidSession.MOTION_SOURCE_ANALOG_LEFT, x, y, port)
    @JvmStatic fun hat(x: Float, y: Float, port: Int) =
        LibretroDroidSession.sendMotionEvent(LibretroDroidSession.MOTION_SOURCE_DPAD, x, y, port)

    @JvmStatic fun speed(n: Int) { LibretroDroidSession.frameSpeed = n }
    @JvmStatic fun sound(on: Boolean) { LibretroDroidSession.audioEnabled = on }
    @JvmStatic fun viewport(l: Float, t: Float, r: Float, b: Float) { LibretroDroidSession.viewport = RectF(l, t, r, b) }

    private fun <T> wait(block: suspend () -> T): T = runBlocking { withTimeout(5000L) { block() } }

    @JvmStatic fun saveState(): ByteArray = wait { LibretroDroidSession.serializeState() }
    @JvmStatic fun loadState(d: ByteArray): Boolean = wait { LibretroDroidSession.unserializeState(d) }
    @JvmStatic fun card(): ByteArray = wait { LibretroDroidSession.serializeSRAM() }
    @JvmStatic fun reset() = wait { LibretroDroidSession.reset() }
    @JvmStatic fun disks(): Int = wait { LibretroDroidSession.getAvailableDisks() }
    @JvmStatic fun disk(): Int = wait { LibretroDroidSession.getCurrentDisk() }
    @JvmStatic fun disk(i: Int) = wait { LibretroDroidSession.changeDisk(i) }
    @JvmStatic fun controller(port: Int, type: Int) = wait { LibretroDroidSession.setControllerType(port, type) }
    @JvmStatic fun screenshot(): Bitmap = wait { LibretroDroidSession.takeScreenshot(640, 480) }
}
