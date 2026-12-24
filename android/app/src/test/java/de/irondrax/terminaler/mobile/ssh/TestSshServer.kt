package de.irondrax.terminaler.mobile.ssh

import org.apache.sshd.server.Environment
import org.apache.sshd.server.ExitCallback
import org.apache.sshd.server.SshServer
import org.apache.sshd.server.auth.keyboard.UserAuthKeyboardInteractiveFactory
import org.apache.sshd.server.auth.password.UserAuthPasswordFactory
import org.apache.sshd.server.channel.ChannelSession
import org.apache.sshd.server.command.Command
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider
import org.apache.sshd.common.channel.Channel
import org.apache.sshd.server.Signal
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import kotlin.concurrent.thread

/**
 * Kleiner SSH-Server für Tests. Die "Shell" zeigt einen Prompt und beantwortet einfache Befehle:
 * "size" zeigt die Terminalgröße, "exit" beendet die Sitzung, alles andere wird zurückgemeldet.
 */
class TestSshServer(keyboardInteractiveOnly: Boolean = false) : AutoCloseable {
    val server: SshServer = SshServer.setUpDefaultServer().apply {
        host = "127.0.0.1"
        port = 0
        keyPairProvider = SimpleGeneratorHostKeyProvider(Files.createTempFile("hostkey", ".ser").also { Files.delete(it) })
        setPasswordAuthenticator { user, pw, _ -> user == "matthias" && pw == "richtig" }
        userAuthFactories = if (keyboardInteractiveOnly) {
            listOf(UserAuthKeyboardInteractiveFactory.INSTANCE)
        } else {
            listOf(UserAuthPasswordFactory.INSTANCE, UserAuthKeyboardInteractiveFactory.INSTANCE)
        }
        setShellFactory { FakeShell() }
        // Befehle neben der Shell: "wc" zählt die Bytes der Eingabe, "warten" endet nie.
        setCommandFactory { _, command -> FakeCommand(command) }
        start()
    }

    val port: Int get() = server.port

    override fun close() = server.stop(true)

    private class FakeCommand(private val command: String) : Command {
        private lateinit var input: InputStream
        private lateinit var out: OutputStream
        private lateinit var exit: ExitCallback
        override fun setInputStream(`in`: InputStream) { input = `in` }
        override fun setOutputStream(o: OutputStream) { out = o }
        override fun setErrorStream(err: OutputStream) = Unit
        override fun setExitCallback(callback: ExitCallback) { exit = callback }
        override fun start(channel: ChannelSession, env: Environment) {
            thread(isDaemon = true) {
                runCatching {
                    if (command == "warten") Thread.sleep(60_000)
                    out.write("$command: ${input.readBytes().size}\n".toByteArray())
                    out.flush()
                    exit.onExit(0)
                }
            }
        }
        override fun destroy(channel: ChannelSession) = Unit
    }

    private class FakeShell : Command {
        private lateinit var input: InputStream
        private lateinit var out: OutputStream
        private lateinit var exit: ExitCallback
        @Volatile private var cols = 0
        @Volatile private var rows = 0

        override fun setInputStream(`in`: InputStream) { input = `in` }
        override fun setOutputStream(o: OutputStream) { out = o }
        override fun setErrorStream(err: OutputStream) = Unit
        override fun setExitCallback(callback: ExitCallback) { exit = callback }

        override fun start(channel: ChannelSession, env: Environment) {
            cols = env.env["COLUMNS"]?.toIntOrNull() ?: 0
            rows = env.env["LINES"]?.toIntOrNull() ?: 0
            env.addSignalListener({ _: Channel, _: Signal ->
                cols = env.env["COLUMNS"]?.toIntOrNull() ?: cols
                rows = env.env["LINES"]?.toIntOrNull() ?: rows
            }, Signal.WINCH)
            thread(isDaemon = true) {
                try {
                    write("matthias@mint:~$ ")
                    val line = StringBuilder()
                    while (true) {
                        val c = input.read()
                        if (c < 0) break
                        if (c == '\r'.code) {
                            when (val cmd = line.toString()) {
                                "size" -> write("\r\n${cols}x$rows\r\nmatthias@mint:~$ ")
                                "exit" -> {
                                    write("\r\nlogout\r\n")
                                    exit.onExit(0)
                                    return@thread
                                }
                                else -> write("\r\nDu hast \"$cmd\" eingegeben\r\nmatthias@mint:~$ ")
                            }
                            line.clear()
                        } else {
                            line.append(c.toChar())
                            write(c.toChar().toString()) // Echo
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }

        private fun write(s: String) {
            out.write(s.toByteArray())
            out.flush()
        }

        override fun destroy(channel: ChannelSession) = Unit
    }
}
