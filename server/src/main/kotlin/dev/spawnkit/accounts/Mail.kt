package dev.spawnkit.accounts

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Sends account emails: verification and reset codes, and notices. */
internal interface MailSender {
    fun send(
        to: String,
        subject: String,
        body: String,
    )

    companion object {
        /**
         * SMTP when `SPAWNKIT_SMTP_HOST` is set. Otherwise the console, but only in local mode (`SPAWNKIT_LOCAL=1`), so
         * codes are never written to a production log. `null` means email sign-in is unavailable.
         */
        fun fromEnvironment(
            env: Map<String, String>,
            local: Boolean,
        ): MailSender? {
            val host = env["SPAWNKIT_SMTP_HOST"]?.trim().orEmpty()
            return when {
                host.isNotEmpty() -> {
                    SmtpMail(
                        host = host,
                        port = env["SPAWNKIT_SMTP_PORT"]?.toIntOrNull() ?: DEFAULT_PORT,
                        user = env["SPAWNKIT_SMTP_USER"]?.ifBlank { null },
                        password = env["SPAWNKIT_SMTP_PASSWORD"]?.ifBlank { null },
                        sender = env["SPAWNKIT_SMTP_FROM"]?.ifBlank { null } ?: "SpawnKit <no-reply@$host>",
                    )
                }

                local -> {
                    ConsoleMail()
                }

                else -> {
                    null
                }
            }
        }

        private const val DEFAULT_PORT = 587
    }
}

/** Local mode only: prints emails to the console, clearly marked as not sent. */
internal class ConsoleMail(
    private val out: (String) -> Unit = ::println,
) : MailSender {
    override fun send(
        to: String,
        subject: String,
        body: String,
    ) {
        out("[SpawnKit local mode: email NOT sent] To: $to | $subject | $body")
    }
}

/** Mail could not be sent; the message says why, without secrets. */
internal class MailException(
    message: String,
) : IOException(message)

/**
 * SMTP on the JDK alone (RFC 5321), always encrypted: STARTTLS (RFC 3207) on port 587 and others, implicit TLS on port
 * 465. The server's certificate must match [host]. AUTH PLAIN or LOGIN (RFC 4954) when [user] is set; the password
 * comes only from the environment and is never logged. The text is sent as UTF-8 in Base64.
 */
internal class SmtpMail(
    private val host: String,
    private val port: Int,
    private val user: String?,
    private val password: String?,
    private val sender: String,
    private val tls: SSLSocketFactory = SSLSocketFactory.getDefault() as SSLSocketFactory,
    private val clock: () -> Long = System::currentTimeMillis,
    private val timeoutMillis: Int = 10_000,
    /** TLS from the first byte (port 465) instead of STARTTLS. */
    private val implicitTls: Boolean = port == IMPLICIT_TLS_PORT,
) : MailSender {
    private val from = MailAddress.parse(sender)

    override fun send(
        to: String,
        subject: String,
        body: String,
    ) {
        val recipient = MailAddress.parse(to)
        val message = message(recipient, subject, body)
        Socket().use { plain ->
            plain.connect(InetSocketAddress(host, port), timeoutMillis)
            plain.soTimeout = timeoutMillis
            if (implicitTls) {
                Conversation(secure(plain)).use { it.deliver(recipient, message, alreadySecure = true) }
            } else {
                Conversation(plain).deliver(recipient, message, alreadySecure = false)
            }
        }
    }

    private fun Conversation.deliver(
        recipient: MailAddress,
        message: String,
        alreadySecure: Boolean,
    ) {
        expect(220)
        var extensions = ehlo()
        var conversation = this
        if (!alreadySecure) {
            if (extensions.none { it.equals("STARTTLS", ignoreCase = true) }) {
                throw MailException("The mail server $host does not offer STARTTLS, so mail is not sent unencrypted.")
            }
            command("STARTTLS", 220)
            conversation = Conversation(secure(socket))
            conversation.expectNothingBuffered(this)
            extensions = conversation.ehlo()
        }
        conversation.run {
            if (user != null) authenticate(extensions)
            command("MAIL FROM:<${from.address}>", 250)
            command("RCPT TO:<${recipient.address}>", 250, 251)
            command("DATA", 354)
            write(message + "\r\n.")
            expect(250)
            runCatching { command("QUIT", 221) }
        }
    }

    private fun Conversation.authenticate(extensions: List<String>) {
        val methods =
            extensions
                .firstOrNull { it.startsWith("AUTH ", ignoreCase = true) || it.startsWith("AUTH=", ignoreCase = true) }
                ?.substring(5)
                ?.uppercase()
                ?.split(' ')
                .orEmpty()
        val name = user.orEmpty()
        val secret = password.orEmpty()
        when {
            "PLAIN" in methods -> {
                command("AUTH PLAIN ${b64("\u0000$name\u0000$secret")}", 235, secret = true)
            }

            "LOGIN" in methods -> {
                command("AUTH LOGIN", 334)
                command(b64(name), 334, secret = true)
                command(b64(secret), 235, secret = true)
            }

            else -> {
                throw MailException("The mail server $host offers no sign-in method SpawnKit supports (PLAIN or LOGIN).")
            }
        }
    }

    private fun secure(plain: Socket): SSLSocket {
        val socket = tls.createSocket(plain, host, port, true) as SSLSocket
        socket.sslParameters = socket.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
        socket.soTimeout = timeoutMillis
        socket.startHandshake()
        return socket
    }

    private fun message(
        recipient: MailAddress,
        subject: String,
        body: String,
    ): String {
        val date = DateTimeFormatter.RFC_1123_DATE_TIME.format(Instant.ofEpochMilli(clock()).atZone(ZoneOffset.UTC))
        val id = "${Tokens.newToken()}@${from.address.substringAfter('@')}"
        val text =
            Base64
                .getMimeEncoder(BASE64_LINE, "\r\n".toByteArray())
                .encodeToString(body.replace("\r\n", "\n").replace("\n", "\r\n").encodeToByteArray())
        return listOf(
            "Date: $date",
            "From: ${from.header()}",
            "To: ${recipient.header()}",
            "Subject: ${encodedWord(subject.replace(Regex("[\r\n]+"), " "))}",
            "Message-ID: <$id>",
            "MIME-Version: 1.0",
            "Content-Type: text/plain; charset=UTF-8",
            "Content-Transfer-Encoding: base64",
            "",
            text,
        ).joinToString("\r\n")
    }

    /** One SMTP connection: commands out, replies in, in US-ASCII lines. */
    private inner class Conversation(
        val socket: Socket,
    ) : Closeable {
        private val input = BufferedInputStream(socket.getInputStream())
        private val output = socket.getOutputStream()

        fun ehlo(): List<String> = command("EHLO spawnkit", 250).drop(1)

        fun command(
            line: String,
            vararg expected: Int,
            secret: Boolean = false,
        ): List<String> {
            write(line)
            return expect(*expected, sent = if (secret) "a sign-in step" else line.substringBefore(':').substringBefore(' '))
        }

        fun write(text: String) {
            output.write("$text\r\n".toByteArray(Charsets.US_ASCII))
            output.flush()
        }

        /** The reply's lines without their codes; throws unless its code is one of [expected]. */
        fun expect(
            vararg expected: Int,
            sent: String = "connecting",
        ): List<String> {
            val lines = mutableListOf<String>()
            while (true) {
                val line = readLine() ?: throw MailException("The mail server $host closed the connection after $sent.")
                if (line.length < 3 || line.take(3).toIntOrNull() == null) {
                    throw MailException("The mail server $host sent an unreadable reply after $sent.")
                }
                lines += line.drop(4)
                if (line.getOrNull(3) != '-') {
                    val code = line.take(3).toInt()
                    if (code !in expected) {
                        throw MailException("The mail server $host refused $sent: ${line.take(MAX_REPLY_SHOWN)}")
                    }
                    return lines
                }
            }
        }

        /** After STARTTLS, nothing may arrive unencrypted (RFC 3207 §6); a reply sitting in the old buffer is refused. */
        fun expectNothingBuffered(old: Conversation) {
            if (old.input.available() > 0) throw MailException("The mail server $host sent data before encryption started.")
        }

        private fun readLine(): String? {
            val bytes = ByteArrayOutputStream()
            while (true) {
                val next = input.read()
                if (next == -1) return if (bytes.size() == 0) null else bytes.toString(Charsets.US_ASCII)
                if (next == '\n'.code) return bytes.toString(Charsets.US_ASCII).removeSuffix("\r")
                if (bytes.size() > MAX_LINE) throw MailException("The mail server $host sent a line that is too long.")
                bytes.write(next)
            }
        }

        override fun close() = socket.close()
    }

    private companion object {
        const val IMPLICIT_TLS_PORT = 465
        const val BASE64_LINE = 76
        const val MAX_LINE = 4_096
        const val MAX_REPLY_SHOWN = 200

        fun b64(text: String): String = Base64.getEncoder().encodeToString(text.encodeToByteArray())
    }
}

/** An email address with an optional display name, from `Name <a@b>` or `a@b`. Header injection is refused. */
internal data class MailAddress(
    val name: String?,
    val address: String,
) {
    fun header(): String = name?.let { "${encodedWord(it)} <$address>" } ?: address

    companion object {
        private val ADDRESS = Regex("[^\\s<>@\"(),;:\\\\\\[\\]]+@[^\\s<>@\"(),;:\\\\\\[\\]]+")

        fun parse(text: String): MailAddress {
            require(text.none { it == '\r' || it == '\n' || it.code == 0 }) { "An email address cannot contain line breaks." }
            val trimmed = text.trim()
            val name =
                trimmed
                    .substringBefore('<', "")
                    .trim()
                    .trim('"')
                    .ifEmpty { null }
            val address = if ('<' in trimmed) trimmed.substringAfter('<').substringBefore('>').trim() else trimmed
            require(ADDRESS.matches(address) && address.all { it.code in 33..126 }) { "Not an email address: $address" }
            return MailAddress(name, address)
        }
    }
}

/** [text] as is when it is plain printable ASCII, else as an RFC 2047 encoded word in UTF-8 Base64. */
internal fun encodedWord(text: String): String =
    if (text.all { it.code in 32..126 } && "=?" !in text && text.none { it in "\"<>()@,;:\\[]" }) {
        text
    } else {
        "=?UTF-8?B?${Base64.getEncoder().encodeToString(text.encodeToByteArray())}?="
    }
