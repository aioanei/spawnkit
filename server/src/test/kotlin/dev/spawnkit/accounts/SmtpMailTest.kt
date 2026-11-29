package dev.spawnkit.accounts

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyStore
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import kotlin.concurrent.thread
import kotlin.io.path.absolutePathString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Account emails over SMTP with the JDK alone (no mail library), against a fake server that speaks TLS. */
class SmtpMailTest {
    private val now = 1_800_000_000_000L

    /** A key store with a self-signed certificate for localhost, made with the JDK's keytool. */
    private val keyStore: KeyStore by lazy {
        val file = Files.createTempDirectory("smtp-test").resolve("server.p12")
        val keytool = Path.of(System.getProperty("java.home"), "bin", "keytool").absolutePathString()
        val process =
            ProcessBuilder(
                keytool,
                "-genkeypair",
                "-alias",
                "smtp",
                "-keyalg",
                "RSA",
                "-keysize",
                "2048",
                "-validity",
                "2",
                "-dname",
                "CN=localhost",
                "-ext",
                "SAN=dns:localhost",
                "-storetype",
                "PKCS12",
                "-keystore",
                file.absolutePathString(),
                "-storepass",
                PASS,
                "-keypass",
                PASS,
            ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        check(process.waitFor() == 0) { "keytool failed: $output" }
        KeyStore.getInstance("PKCS12").apply { Files.newInputStream(file).use { load(it, PASS.toCharArray()) } }
    }

    private val serverTls: SSLContext by lazy {
        SSLContext.getInstance("TLS").apply {
            init(KeyManagerFactory.getInstance("PKIX").apply { init(keyStore, PASS.toCharArray()) }.keyManagers, null, null)
        }
    }

    /** Trusts only the fake server's certificate, as a real client trusts the public CAs. */
    private val clientTls: SSLSocketFactory by lazy {
        SSLContext
            .getInstance("TLS")
            .apply { init(null, TrustManagerFactory.getInstance("PKIX").apply { init(keyStore) }.trustManagers, null) }
            .socketFactory
    }

    private val servers = mutableListOf<FakeSmtp>()

    @AfterTest
    fun stop() = servers.forEach { it.close() }

    private fun server(
        startTls: Boolean = true,
        auth: String = "AUTH PLAIN LOGIN",
        rcptReply: String = "250 OK",
        implicitTls: Boolean = false,
    ) = FakeSmtp(serverTls, startTls, auth, rcptReply, implicitTls).also { servers += it }

    private fun mail(
        port: Int,
        user: String? = "ada",
        sender: String = "SpawnKit <no-reply@arcade.example.org>",
    ) = SmtpMail("localhost", port, user, "s3cret pass", sender, clientTls, { now })

    @Test
    fun aMessageIsSentAfterStartTlsWithSignInAndUtf8Text() {
        val smtp = server()
        mail(smtp.port).send("ada@example.com", "Your SpawnKit code: 123456", "Hi Ada!\nYour code is 123456. Ça va?")

        val commands = smtp.commands
        val starttls = commands.indexOf("STARTTLS")
        assertTrue(starttls in 0 until commands.indexOfFirst { it.startsWith("AUTH") }, "sign-in only after encryption: $commands")
        assertTrue(smtp.encryptedCommands.any { it.startsWith("AUTH PLAIN ") }, "AUTH went over TLS")
        val plain = Base64.getDecoder().decode(commands.first { it.startsWith("AUTH PLAIN ") }.removePrefix("AUTH PLAIN ")).decodeToString()
        assertEquals("\u0000ada\u0000s3cret pass", plain)
        assertContains(commands, "MAIL FROM:<no-reply@arcade.example.org>")
        assertContains(commands, "RCPT TO:<ada@example.com>")

        val message = smtp.messages.single()
        assertContains(message, "From: SpawnKit <no-reply@arcade.example.org>\r\n")
        assertContains(message, "To: ada@example.com\r\n")
        assertContains(message, "Content-Type: text/plain; charset=UTF-8\r\n")
        assertContains(message, "Date: Fri, 15 Jan 2027 08:00:00 GMT\r\n")
        val subject =
            message
                .lines()
                .first { it.startsWith("Subject: ") }
                .removePrefix("Subject: ")
                .trim()
        assertEquals("=?UTF-8?B?${Base64.getEncoder().encodeToString("Your SpawnKit code: 123456".encodeToByteArray())}?=", subject)
        val body = message.substringAfter("\r\n\r\n").replace("\r\n", "")
        assertEquals("Hi Ada!\r\nYour code is 123456. Ça va?", Base64.getDecoder().decode(body).decodeToString())
        assertFalse("s3cret" in message)
    }

    @Test
    fun aServerWithoutStartTlsGetsNoPasswordAndNoMail() {
        val smtp = server(startTls = false)
        val problem = assertFailsWith<MailException> { mail(smtp.port).send("ada@example.com", "Code", "123456") }
        assertContains(problem.message.orEmpty(), "does not offer STARTTLS")
        assertTrue(smtp.commands.none { it.startsWith("AUTH") || it.startsWith("MAIL") }, smtp.commands.toString())
    }

    @Test
    fun loginIsUsedWhenPlainIsNotOfferedAndRefusalsSayWhy() {
        val smtp = server(auth = "AUTH LOGIN", rcptReply = "550 5.1.1 No such user here")
        val problem = assertFailsWith<MailException> { mail(smtp.port).send("nobody@example.com", "Code", "123456") }
        assertContains(problem.message.orEmpty(), "refused RCPT: 550 5.1.1 No such user here")
        assertContains(smtp.commands, "AUTH LOGIN")
        assertContains(smtp.commands, Base64.getEncoder().encodeToString("ada".encodeToByteArray()))
        assertTrue(smtp.messages.isEmpty())
    }

    @Test
    fun implicitTlsAndNoSignInWithoutAUser() {
        val smtp = server(implicitTls = true)
        SmtpMail("localhost", smtp.port, null, null, "no-reply@arcade.example.org", clientTls, { now }, implicitTls = true)
            .send("ada@example.com", "Code", "123456")
        assertTrue(smtp.commands.none { it.startsWith("AUTH") || it == "STARTTLS" }, smtp.commands.toString())
        assertEquals(1, smtp.messages.size)
    }

    @Test
    fun anUntrustedCertificateStopsBeforeSignIn() {
        val smtp = server()
        val untrusting = SmtpMail("localhost", smtp.port, "ada", "s3cret pass", "no-reply@arcade.example.org", timeoutMillis = 5_000)
        assertFailsWith<Exception> { untrusting.send("ada@example.com", "Code", "123456") }
        assertTrue(smtp.commands.none { it.startsWith("AUTH") }, smtp.commands.toString())
    }

    @Test
    fun headerInjectionIsRefused() {
        val smtp = server()
        assertFailsWith<IllegalArgumentException> { mail(smtp.port).send("ada@example.com\r\nBcc: eve@example.com", "Code", "1") }
        assertFailsWith<IllegalArgumentException> { mail(smtp.port, sender = "SpawnKit <a@b>\nBcc: eve@example.com") }
        mail(smtp.port).send("ada@example.com", "Code\r\nBcc: eve@example.com", "1")
        assertFalse("\r\nBcc:" in smtp.messages.single(), "line breaks in a subject become spaces")
    }

    private companion object {
        const val PASS = "changeit"
    }
}

/** A minimal SMTP server for one test: EHLO, STARTTLS, AUTH, MAIL, RCPT, DATA and QUIT, recording what it got. */
private class FakeSmtp(
    private val tls: SSLContext,
    private val startTls: Boolean,
    private val auth: String,
    private val rcptReply: String,
    private val implicitTls: Boolean,
) : AutoCloseable {
    private val listener = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    val port: Int = listener.localPort
    val commands = CopyOnWriteArrayList<String>()
    val encryptedCommands = CopyOnWriteArrayList<String>()
    val messages = CopyOnWriteArrayList<String>()

    init {
        thread(isDaemon = true) { runCatching { listener.accept().use(::serve) } }
    }

    private fun upgrade(socket: Socket): SSLSocket =
        (tls.socketFactory.createSocket(socket, "localhost", socket.port, true) as SSLSocket).apply {
            useClientMode = false
            startHandshake()
        }

    private fun serve(accepted: Socket) {
        var socket: Socket = if (implicitTls) upgrade(accepted) else accepted
        var encrypted = implicitTls
        var reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.US_ASCII))
        var writer = OutputStreamWriter(socket.getOutputStream(), Charsets.US_ASCII)

        fun reply(text: String) {
            writer.write("$text\r\n")
            writer.flush()
        }
        reply("220 fake ESMTP")
        var loginStep = 0
        while (true) {
            val line = reader.readLine() ?: return
            commands += line
            if (encrypted) encryptedCommands += line
            when {
                loginStep == 1 -> {
                    loginStep = 2
                    reply("334 UGFzc3dvcmQ6")
                }

                loginStep == 2 -> {
                    loginStep = 0
                    reply("235 OK")
                }

                line.startsWith("EHLO") -> {
                    val features = listOfNotNull("250-fake", if (startTls && !encrypted) "250-STARTTLS" else null, "250 $auth")
                    features.forEach(::reply)
                }

                line == "STARTTLS" -> {
                    reply("220 Go ahead")
                    socket = upgrade(socket)
                    encrypted = true
                    reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.US_ASCII))
                    writer = OutputStreamWriter(socket.getOutputStream(), Charsets.US_ASCII)
                }

                line.startsWith("AUTH PLAIN") -> {
                    reply("235 OK")
                }

                line == "AUTH LOGIN" -> {
                    loginStep = 1
                    reply("334 VXNlcm5hbWU6")
                }

                line.startsWith("MAIL FROM:") -> {
                    reply("250 OK")
                }

                line.startsWith("RCPT TO:") -> {
                    reply(rcptReply)
                }

                line == "DATA" -> {
                    reply("354 End with .")
                    val message = StringBuilder()
                    while (true) {
                        val data = reader.readLine() ?: return
                        if (data == ".") break
                        message.append(data).append("\r\n")
                    }
                    messages += message.toString()
                    reply("250 Queued")
                }

                line == "QUIT" -> {
                    reply("221 Bye")
                    return
                }

                else -> {
                    reply("500 Unknown")
                }
            }
        }
    }

    override fun close() = listener.close()
}
