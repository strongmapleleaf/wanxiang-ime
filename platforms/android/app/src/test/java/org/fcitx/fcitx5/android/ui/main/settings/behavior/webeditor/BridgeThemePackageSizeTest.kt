/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.ui.main.settings.behavior.webeditor

import android.os.Looper
import org.fcitx.fcitx5.android.FcitxApplication
import org.fcitx.fcitx5.android.data.theme.CustomThemeSerializer
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.data.theme.ThemePreset
import org.fcitx.fcitx5.android.ui.main.settings.behavior.editor.EditorApplicationShadow
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.Socket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlinx.serialization.json.Json

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Config.OLDEST_SDK], application = FcitxApplication::class, shadows = [EditorApplicationShadow::class])
class BridgeThemePackageSizeTest {
    private val name = "bridge-package-size-test"
    private val mb = 1024 * 1024
    private lateinit var session: ImeWebEditorBridgeServer.Session
    private lateinit var cookie: String

    @Before fun startPairedBridge() {
        ImeWebEditorBridgeServer.stop()
        session = ImeWebEditorBridgeServer.start()
        cookie = send("POST", "/pair", "code=${session.pairingCode}".toByteArray(), paired = false)
            .lineSequence().first { it.startsWith("Set-Cookie: ") }
            .removePrefix("Set-Cookie: ").substringBefore(';')
    }

    @After fun stopBridge() {
        ImeWebEditorBridgeServer.stop()
        ThemeManager.deleteTheme(name)
    }

    /** [length] lets a test declare a large body without sending it. */
    private fun send(method: String, path: String, body: ByteArray = ByteArray(0),
                     paired: Boolean = true, length: Int = body.size): String =
        Socket("127.0.0.1", session.port).use { socket ->
            socket.soTimeout = 10_000
            val headers = "$method $path HTTP/1.1\r\nHost: 127.0.0.1:${session.port}\r\n" +
                "Content-Length: $length\r\n" + (if (paired) "Cookie: $cookie\r\n" else "") + "\r\n"
            socket.getOutputStream().apply { write(headers.toByteArray()); write(body); flush() }
            socket.getInputStream().bufferedReader().readText()
        }

    @Test fun aThemeWithALargeWallpaperCanBeSaved() {
        val wallpaper = Random(1).nextBytes(5 * mb)
        val theme = ThemePreset.PixelLight.deriveCustomBackground(name, "crop.png", "source.jpg")
        val zip = ByteArrayOutputStream().also { bytes ->
            ZipOutputStream(bytes).use { out ->
                mapOf(
                    "crop.png" to byteArrayOf(1, 2, 3),
                    "source.jpg" to wallpaper,
                    "$name.json" to Json.encodeToString(CustomThemeSerializer, theme).toByteArray()
                ).forEach { (path, data) -> out.putNextEntry(ZipEntry(path)); out.write(data) }
            }
        }.toByteArray()
        // The bridge applies themes on the main thread, so keep it running while the request waits.
        val reply = CompletableFuture.supplyAsync { send("PUT", "/api/v1/theme/package?name=$name", zip) }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
        while (!reply.isDone && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        val saved = reply.get(1, TimeUnit.SECONDS)
        assertTrue(saved, saved.startsWith("HTTP/1.1 200"))
        val background = (ThemeManager.getTheme(name) as Theme.Custom).backgroundImage!!
        assertArrayEquals(wallpaper, File(background.srcFilePath).readBytes())
    }

    @Test fun otherRequestsKeepTheirLimits() {
        val tooLarge = "HTTP/1.1 413"
        send("PUT", "/api/v1/theme/package", length = 16 * mb + 1).let { assertTrue(it, it.startsWith(tooLarge)) }
        send("PUT", "/api/v1/layout", length = 4 * mb + 1).let { assertTrue(it, it.startsWith(tooLarge)) }
        // An unpaired client is refused without waiting for the body it announced.
        send("PUT", "/api/v1/theme/package", paired = false, length = 4 * mb + 1)
            .let { assertTrue(it, it.startsWith("HTTP/1.1 401")) }
    }
}
