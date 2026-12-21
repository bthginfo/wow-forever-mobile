package app.gamenative.ui.screen.wow.auth

import android.app.Application
import app.gamenative.BuildConfig
import app.gamenative.PluviaApp
import app.gamenative.events.AndroidEvent
import com.winlator.container.Container
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest

/** Starts the real coordinator and its loopback listener, but never a Wine helper or BGS connection. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class BattleNetBrowserLoginTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Before
    fun reset() {
        BattleNetBrowserLogin.cancel()
    }

    @After
    fun closeOutstandingAttempt() {
        BattleNetBrowserLogin.cancel()
    }

    @Test
    fun callbackFromPreviousAttemptCannotAbortItsReplacement() {
        val first = container("first")
        BattleNetBrowserLogin.start(RuntimeEnvironment.getApplication(), first)
        val staleUi = BattleNetBrowserLogin.ui.value
        val firstRequest = request(first)

        val second = container("second")
        BattleNetBrowserLogin.start(RuntimeEnvironment.getApplication(), second)
        val currentUi = BattleNetBrowserLogin.ui.value
        val secondRequest = request(second)
        var forcedClose = false
        val listener: (AndroidEvent.ForceCloseApp) -> Unit = { forcedClose = true }
        PluviaApp.events.on<AndroidEvent.ForceCloseApp, Unit>(listener)
        try {
            BattleNetBrowserLogin.abort(staleUi)

            assertSame(currentUi, BattleNetBrowserLogin.ui.value)
            assertTrue(secondRequest.isFile)
            assertFalse(firstRequest.exists())
            assertFalse(forcedClose)
        } finally {
            PluviaApp.events.off<AndroidEvent.ForceCloseApp, Unit>(listener)
        }
    }

    @Test
    fun staleBrowserTicketIsWipedWithoutChangingCurrentAttempt() {
        val container = container("current")
        BattleNetBrowserLogin.start(RuntimeEnvironment.getApplication(), container)
        val currentUi = BattleNetBrowserLogin.ui.value
        val staleBrowser = BattleNetBrowserLogin.Ui.Browser("https://eu.battle.net/login/")
        val ticket = "not-a-real-session".toByteArray()

        BattleNetBrowserLogin.submit(staleBrowser, ticket)
        BattleNetBrowserLogin.webError(staleBrowser, "An old page failed")

        assertArrayEquals(ByteArray(ticket.size), ticket)
        assertSame(currentUi, BattleNetBrowserLogin.ui.value)
        assertTrue(request(container).isFile)
    }

    @Test
    fun unexpectedGuestExitPreservesErrorAcrossAutomaticCleanup() {
        val container = container("exited")
        BattleNetBrowserLogin.start(RuntimeEnvironment.getApplication(), container)
        val request = request(container)
        val port = request.readLines().first().toInt()

        BattleNetBrowserLogin.guestExited()
        val failure = BattleNetBrowserLogin.ui.value
        assertTrue(failure is BattleNetBrowserLogin.Ui.Failed)
        BattleNetBrowserLogin.cancel(preserveFailure = true)
        BattleNetBrowserLogin.guestExited()

        assertSame(failure, BattleNetBrowserLogin.ui.value)
        assertFalse(request.exists())
        assertListenerClosed(port)

        BattleNetBrowserLogin.cancel()
        assertSame(BattleNetBrowserLogin.Ui.Idle, BattleNetBrowserLogin.ui.value)
    }

    @Test
    fun launchArgumentsReachWineWithoutQuoteCharacters() {
        val container = container("arguments")
        val command = BattleNetBrowserLogin.start(RuntimeEnvironment.getApplication(), container)
        val request = request(container)

        // The launcher splits the command with ProcessHelper.splitCommand, which keeps quote characters.
        val arguments = com.winlator.core.ProcessHelper.splitCommand(command).toList()

        val expected = listOf(
            "C:\\wow-session\\wow-session-bridge.exe",
            "C:\\wow-session\\${request.name}",
            "G:\\_forever_\\Wow-ARM64.exe",
            "-launcherlogin",
            "-uid",
            "wowf",
            "-d3d11",
        ) + if (BuildConfig.PIXEL_VULKAN_TEST) listOf("--check-d3d11") else emptyList()
        assertEquals(expected, arguments)
        BattleNetBrowserLogin.cancel()
    }

    @Test
    fun graphicsFailureClosesTheBridgeBeforeBrowserSignIn() {
        assumeTrue(BuildConfig.PIXEL_VULKAN_TEST)
        val container = container("graphics-failure")
        BattleNetBrowserLogin.start(RuntimeEnvironment.getApplication(), container)
        val config = request(container).readLines()
        val nonce = config[1].chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val digest = MessageDigest.getInstance("SHA-256")

        Socket("127.0.0.1", config[0].toInt()).use { child ->
            child.soTimeout = 5000
            child.getOutputStream().write(digest.digest("WOW-SESSION-CLIENT-1".toByteArray() + nonce))
            val input = DataInputStream(child.getInputStream())
            val serverProof = ByteArray(32).also(input::readFully)
            assertArrayEquals(digest.digest("WOW-SESSION-SERVER-1".toByteArray() + nonce), serverProof)
            DataOutputStream(child.getOutputStream()).apply {
                writeInt(17)
                writeBytes("GRAPHICS 887A0004")
                flush()
            }
            assertEquals(-1, input.read())
            val failure = BattleNetBrowserLogin.ui.value as BattleNetBrowserLogin.Ui.Failed
            assertTrue(failure.text.contains("0x887A0004"))
        }
    }

    @Test
    fun browserLaunchRemovesFilesFromPriorSavedSignIn() {
        val container = container("old-login")
        val game = File(container.rootDir.parentFile, "game")
        val files = listOf("_forever_", "_classic_beta_").flatMap { flavor ->
            val directory = File(game, flavor).apply { mkdirs() }
            listOf("login.txt", "login.txt.new", "login.txt.bak").map { name ->
                File(directory, name).apply { writeText("legacy sign-in fixture") }
            }
        }

        val command = BattleNetBrowserLogin.start(RuntimeEnvironment.getApplication(), container)

        assertTrue(command.contains("-launcherlogin"))
        assertTrue(files.none { it.exists() })
        assertTrue(File(game, ".build.info").isFile)
    }

    @Test
    fun cancelRemovesThePrivateCapabilityAndClosesTheListener() {
        val container = container("cancelled")
        BattleNetBrowserLogin.start(RuntimeEnvironment.getApplication(), container)
        val request = request(container)
        val port = request.readLines().first().toInt()

        BattleNetBrowserLogin.cancel()

        assertSame(BattleNetBrowserLogin.Ui.Idle, BattleNetBrowserLogin.ui.value)
        assertFalse(request.exists())
        assertListenerClosed(port)
    }

    private fun container(name: String): Container {
        val root = temporaryFolder.newFolder(name)
        val game = File(root, "game").apply { mkdirs() }
        File(game, ".build.info").writeText(
            "Branch!STRING:0|Active!DEC:1|Version!STRING:0|Product!STRING:0\n" +
                "eu|1|1.60.1.70938|wowf\n",
        )
        File(game, "_forever_").mkdirs()
        return Container(name).apply {
            rootDir = File(root, "prefix").apply { mkdirs() }
            drives = "G:${game.absolutePath}"
            executablePath = "G:\\_forever_\\Wow-ARM64.exe"
        }
    }

    private fun request(container: Container): File = File(container.rootDir, ".wine/drive_c/wow-session")
        .listFiles()!!.single { it.name.startsWith("request-") }

    private fun assertListenerClosed(port: Int) {
        var connected = false
        try {
            Socket().use {
                it.connect(InetSocketAddress("127.0.0.1", port), 500)
                connected = true
            }
        } catch (_: IOException) {
            // Expected: closing the attempt releases the listening socket synchronously.
        }
        assertFalse("Cancelled browser login still accepts connections", connected)
    }

    @Test
    fun bootSplashFollowsSignInAndWaitsForTheGameWindowAfterTheHandoff() {
        assertEquals(
            app.gamenative.R.string.mobile_browser_starting,
            BattleNetBrowserLogin.bootSplashText(app.gamenative.R.string.mobile_browser_starting),
        )
        assertEquals(
            app.gamenative.R.string.mobile_boot_waiting_window,
            BattleNetBrowserLogin.bootSplashText(app.gamenative.R.string.mobile_browser_handed_off),
        )
        assertEquals(null, BattleNetBrowserLogin.bootSplashText(app.gamenative.R.string.mobile_browser_failed))
        assertEquals(null, BattleNetBrowserLogin.bootSplashText(app.gamenative.R.string.mobile_browser_cancelled))
    }
}
