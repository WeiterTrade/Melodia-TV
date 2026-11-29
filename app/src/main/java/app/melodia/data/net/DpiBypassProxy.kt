package app.melodia.data.net

import android.util.Log
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * Локальный HTTP-прокси (127.0.0.1) против замедления по DPI.
 *
 * Для HTTPS (метод CONNECT) первый пакет клиента — TLS ClientHello с именем сайта —
 * отправляется серверу не целиком, а несколькими маленькими TCP-сегментами.
 * Часть систем DPI не собирает такие сегменты и пропускает соединение без замедления.
 * Сам трафик не расшифровывается и не меняется — меняется только нарезка на пакеты.
 */
class DpiBypassProxy {
    /** Способы нарезки первого пакета — перебираются автоматически, лучший запоминается. */
    enum class Strategy(val title: String) {
        SPLIT_1("нарезка 1 байт"),
        SPLIT_SNI("нарезка по имени сайта"),
        SPLIT_SNI_FINE("мелкая нарезка имени сайта"),
        SPLIT_SNI_SLOW("нарезка с паузами"),
    }

    @Volatile var strategy: Strategy = Strategy.SPLIT_SNI
    @Volatile private var server: ServerSocket? = null

    val port: Int get() = server?.localPort ?: -1
    val isRunning: Boolean get() = server?.isClosed == false

    @Synchronized
    fun start(): Int {
        server?.takeIf { !it.isClosed }?.let { return it.localPort }
        val s = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        server = s
        thread(name = "dpi-proxy", isDaemon = true) {
            while (!s.isClosed) {
                val client = runCatching { s.accept() }.getOrNull() ?: break
                thread(name = "dpi-conn", isDaemon = true) { handle(client) }
            }
        }
        return s.localPort
    }

    @Synchronized
    fun stop() {
        runCatching { server?.close() }
        server = null
    }

    private fun handle(client: Socket) {
        client.use { c ->
            runCatching {
                c.tcpNoDelay = true
                val input = c.getInputStream()
                val out = c.getOutputStream()
                val header = readHeader(input) ?: return
                val requestLine = header.lineSequence().first()
                val parts = requestLine.split(" ")
                if (parts.size < 2) return

                if (parts[0].equals("CONNECT", ignoreCase = true)) {
                    val (host, port) = hostPort(parts[1], 443)
                    Socket().use { remote ->
                        remote.tcpNoDelay = true
                        remote.connect(InetSocketAddress(host, port), 15_000)
                        out.write("HTTP/1.1 200 Connection established\r\n\r\n".toByteArray())
                        out.flush()
                        // Первый пакет клиента (ClientHello) — нарезкой
                        val buf = ByteArray(16 * 1024)
                        val n = input.read(buf)
                        if (n <= 0) return
                        sendSplit(remote.getOutputStream(), buf, n)
                        pipe(input, remote.getOutputStream(), remote.getInputStream(), out)
                    }
                } else {
                    // Обычный HTTP: пересылаем запрос как есть
                    val url = parts[1]
                    val hostLine = header.lineSequence().firstOrNull { it.startsWith("Host:", true) }
                        ?.substringAfter(':')?.trim() ?: Regex("https?://([^/]+)").find(url)?.groupValues?.get(1) ?: return
                    val (host, port) = hostPort(hostLine, 80)
                    Socket().use { remote ->
                        remote.connect(InetSocketAddress(host, port), 15_000)
                        val path = url.replaceFirst(Regex("^https?://[^/]+"), "").ifBlank { "/" }
                        val rewritten = header.replaceFirst(requestLine, "${parts[0]} $path ${parts.getOrElse(2) { "HTTP/1.1" }}")
                        remote.getOutputStream().write(rewritten.toByteArray())
                        pipe(input, remote.getOutputStream(), remote.getInputStream(), out)
                    }
                }
            }.onFailure { Log.d("DpiBypassProxy", "conn: ${it.message}") }
        }
    }

    /** ClientHello режется на сегменты по выбранной стратегии. */
    private fun sendSplit(out: OutputStream, data: ByteArray, n: Int) {
        val s = strategy
        val cuts = sortedSetOf(1)
        val sni = sniOffset(data, n)
        when (s) {
            Strategy.SPLIT_1 -> {}
            Strategy.SPLIT_SNI, Strategy.SPLIT_SNI_SLOW -> sni?.let { off ->
                if (off in 2 until n) { cuts += off; if (off + 3 < n) cuts += off + 3 }
            }
            Strategy.SPLIT_SNI_FINE -> sni?.let { off ->
                // имя сайта уходит по 2 байта
                var p = off
                while (p < minOf(n, off + 40)) { cuts += p; p += 2 }
            }
        }
        val pause = if (s == Strategy.SPLIT_SNI_SLOW) 30L else 3L
        var prev = 0
        for (cut in cuts + n) {
            if (cut <= prev || cut > n) continue
            out.write(data, prev, cut - prev)
            out.flush()
            prev = cut
            Thread.sleep(pause) // отдельные TCP-сегменты
        }
    }

    /** Позиция имени сайта (SNI) в ClientHello, если удаётся найти. */
    private fun sniOffset(d: ByteArray, n: Int): Int? = runCatching {
        if (n < 43 || d[0].toInt() != 0x16) return null
        var p = 43
        p += 1 + (d[p].toInt() and 0xff)                                     // session id
        p += 2 + (((d[p].toInt() and 0xff) shl 8) or (d[p + 1].toInt() and 0xff)) // cipher suites
        p += 1 + (d[p].toInt() and 0xff)                                     // compression
        val extEnd = p + 2 + (((d[p].toInt() and 0xff) shl 8) or (d[p + 1].toInt() and 0xff))
        p += 2
        while (p + 4 <= minOf(extEnd, n)) {
            val type = ((d[p].toInt() and 0xff) shl 8) or (d[p + 1].toInt() and 0xff)
            val len = ((d[p + 2].toInt() and 0xff) shl 8) or (d[p + 3].toInt() and 0xff)
            if (type == 0) return p + 4 + 5 // начало строки с именем
            p += 4 + len
        }
        null
    }.getOrNull()

    private fun pipe(cin: InputStream, rout: OutputStream, rin: InputStream, cout: OutputStream) {
        val up = thread(isDaemon = true) { copy(cin, rout) }
        copy(rin, cout)
        up.join(1000)
    }

    private fun copy(from: InputStream, to: OutputStream) {
        val buf = ByteArray(32 * 1024)
        runCatching {
            while (true) {
                val n = from.read(buf)
                if (n < 0) break
                to.write(buf, 0, n)
                to.flush()
            }
        }
        runCatching { to.close() }
    }

    private fun readHeader(input: InputStream): String? {
        val sb = StringBuilder()
        while (sb.length < 16 * 1024) {
            val b = input.read()
            if (b < 0) return null
            sb.append(b.toChar())
            if (sb.endsWith("\r\n\r\n")) return sb.toString()
        }
        return null
    }

    private fun hostPort(s: String, defPort: Int): Pair<String, Int> {
        val h = s.substringBefore('/')
        return if (h.startsWith("[")) h.substringBefore(']').drop(1) to (h.substringAfter("]:", "").toIntOrNull() ?: defPort)
        else h.substringBefore(':') to (h.substringAfter(':', "").toIntOrNull() ?: defPort)
    }
}
