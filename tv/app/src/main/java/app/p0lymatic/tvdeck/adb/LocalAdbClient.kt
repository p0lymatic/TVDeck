package app.p0lymatic.tvdeck.adb

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger

enum class AdbState {
    DISCONNECTED,
    CONNECTING,
    AWAITING_AUTH,
    CONNECTED,
    ERROR
}

data class ShellResult(
    val output: String,
    val ok: Boolean,
    val error: String? = null
)

class LocalAdbClient(
    filesDir: File,
    private val apkPath: String = "",
    private val host: String = "127.0.0.1",
    private val port: Int = 5555
) {
    private val crypto = AdbCrypto(filesDir)
    private val mutex = Mutex()
    private val inputMutex = Mutex()
    private val localIdCounter = AtomicInteger(1)

    private var socket: Socket? = null
    private var input: DataInputStream? = null
    private var output: OutputStream? = null
    private var maxPayload = 256 * 1024

    // Dedicated persistent connection for low-latency InputDaemon
    private var inputSocket: Socket? = null
    private var inputIn: DataInputStream? = null
    private var inputOut: OutputStream? = null
    private var inputLocalId: Int = 0
    private var inputRemoteId: Int = 0
    @Volatile
    private var inputReady: Boolean = false

    private val _state = MutableStateFlow(AdbState.DISCONNECTED)
    val state: StateFlow<AdbState> = _state

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError

    suspend fun ensureConnected(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (_state.value == AdbState.CONNECTED && socket?.isConnected == true && socket?.isClosed == false) {
                return@withContext true
            }
            connectLocked()
        }
    }

    suspend fun reconnect(): Boolean = withContext(Dispatchers.IO) {
        inputMutex.withLock { closeInputLocked() }
        mutex.withLock {
            closeLocked()
            connectLocked()
        }
    }

    suspend fun sendFastInputLine(line: String): Boolean = withContext(Dispatchers.IO) {
        if (apkPath.isEmpty()) return@withContext false
        if (_state.value != AdbState.CONNECTED) {
            if (!ensureConnected()) return@withContext false
        }
        inputMutex.withLock {
            if (!inputReady || inputSocket?.isClosed != false) {
                if (!startInputDaemonLocked()) return@withContext false
            }
            return@withContext try {
                val out = inputOut ?: return@withContext false
                val data = "$line\n".toByteArray(Charsets.UTF_8)
                sendRawPacket(out, CMD_WRTE, inputLocalId, inputRemoteId, data)
                true
            } catch (_: Exception) {
                closeInputLocked()
                false
            }
        }
    }

    private fun startInputDaemonLocked(): Boolean {
        closeInputLocked()
        return try {
            val s = Socket()
            s.connect(InetSocketAddress(host, port), 3000)
            s.tcpNoDelay = true
            s.soTimeout = 10000
            val inp = DataInputStream(s.getInputStream())
            val out = s.getOutputStream()

            sendRawPacket(out, CMD_CNXN, 0x01000000, 256 * 1024, "host::\u0000".toByteArray(Charsets.UTF_8))
            var sentSig = false
            while (true) {
                val pkt = readRawPacket(inp)
                when (pkt.cmd) {
                    CMD_CNXN -> break
                    CMD_AUTH -> {
                        if (pkt.arg0 == AUTH_TOKEN && !sentSig) {
                            sentSig = true
                            sendRawPacket(out, CMD_AUTH, AUTH_SIGNATURE, 0, crypto.signToken(pkt.payload))
                        } else {
                            // Need interactive auth first via main connection
                            s.close()
                            return false
                        }
                    }
                    else -> {
                        s.close()
                        return false
                    }
                }
            }

            val lid = 777
            val cmd = "shell:CLASSPATH=$apkPath app_process / app.p0lymatic.tvdeck.adb.InputDaemon\u0000"
            sendRawPacket(out, CMD_OPEN, lid, 0, cmd.toByteArray(Charsets.UTF_8))

            var rid = 0
            var ready = false
            val deadline = System.currentTimeMillis() + 6000L
            while (System.currentTimeMillis() < deadline) {
                val pkt = readRawPacket(inp)
                when (pkt.cmd) {
                    CMD_OKAY -> if (pkt.arg1 == lid && rid == 0) rid = pkt.arg0
                    CMD_WRTE -> if (pkt.arg1 == lid) {
                        if (rid == 0) rid = pkt.arg0
                        sendRawPacket(out, CMD_OKAY, lid, rid, ByteArray(0))
                        val text = pkt.payload.toString(Charsets.UTF_8)
                        if (text.contains("READY")) {
                            ready = true
                            break
                        }
                        if (text.contains("ERR:")) break
                    }
                    CMD_CLSE -> if (pkt.arg1 == lid) break
                }
            }

            if (!ready || rid == 0) {
                s.close()
                return false
            }

            s.soTimeout = 0
            inputSocket = s
            inputIn = inp
            inputOut = out
            inputLocalId = lid
            inputRemoteId = rid
            inputReady = true

            // Background reader to keep adbd ACKs flowing and detect stream close
            Thread {
                try {
                    while (inputReady) {
                        val pkt = readRawPacket(inp)
                        if (pkt.cmd == CMD_WRTE && pkt.arg1 == lid) {
                            synchronized(out) {
                                sendRawPacket(out, CMD_OKAY, lid, rid, ByteArray(0))
                            }
                        } else if (pkt.cmd == CMD_CLSE && pkt.arg1 == lid) {
                            break
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    inputReady = false
                }
            }.apply {
                isDaemon = true
                name = "TVDeck-InputDaemon-Reader"
                start()
            }
            true
        } catch (_: Exception) {
            closeInputLocked()
            false
        }
    }

    private fun closeInputLocked() {
        inputReady = false
        try { inputIn?.close() } catch (_: Exception) {}
        try { inputOut?.close() } catch (_: Exception) {}
        try { inputSocket?.close() } catch (_: Exception) {}
        inputIn = null
        inputOut = null
        inputSocket = null
        inputLocalId = 0
        inputRemoteId = 0
    }

    private fun connectLocked(): Boolean {
        _state.value = AdbState.CONNECTING
        _lastError.value = null
        try {
            val s = Socket()
            s.connect(InetSocketAddress(host, port), 5000)
            s.soTimeout = 10000
            socket = s
            input = DataInputStream(s.getInputStream())
            output = s.getOutputStream()

            sendPacket(CMD_CNXN, 0x01000000, maxPayload, "host::\u0000".toByteArray(Charsets.UTF_8))

            var sentSignature = false
            while (true) {
                val pkt = readPacket()
                when (pkt.cmd) {
                    CMD_CNXN -> {
                        if (pkt.arg1 > 0) maxPayload = minOf(pkt.arg1, 256 * 1024)
                        _state.value = AdbState.CONNECTED
                        return true
                    }
                    CMD_AUTH -> {
                        if (pkt.arg0 == AUTH_TOKEN) {
                            if (!sentSignature) {
                                sentSignature = true
                                val sig = crypto.signToken(pkt.payload)
                                sendPacket(CMD_AUTH, AUTH_SIGNATURE, 0, sig)
                            } else {
                                _state.value = AdbState.AWAITING_AUTH
                                s.soTimeout = 45000
                                val pubKey = crypto.getAdbPublicKeyPayload()
                                sendPacket(CMD_AUTH, AUTH_RSAPUBLICKEY, 0, pubKey)
                            }
                        } else {
                            throw IllegalStateException("Unexpected AUTH type ${pkt.arg0}")
                        }
                    }
                    else -> throw IllegalStateException("Unexpected handshake packet 0x${pkt.cmd.toString(16)}")
                }
            }
        } catch (e: Exception) {
            closeLocked()
            _state.value = AdbState.ERROR
            _lastError.value = e.message ?: e.javaClass.simpleName
            return false
        }
    }

    suspend fun shell(command: String): ShellResult = withContext(Dispatchers.IO) {
        val bytes = shellBytes(command)
        if (bytes == null) {
            ShellResult("", false, _lastError.value ?: "ADB not connected")
        } else {
            ShellResult(bytes.toString(Charsets.UTF_8), true)
        }
    }

    suspend fun shellBytes(command: String): ByteArray? = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (_state.value != AdbState.CONNECTED || socket?.isClosed != false) {
                if (!connectLocked()) return@withContext null
            }
            try {
                socket?.soTimeout = 30000
                val localId = localIdCounter.getAndIncrement()
                sendPacket(CMD_OPEN, localId, 0, "shell:$command\u0000".toByteArray(Charsets.UTF_8))

                var remoteId = 0
                val out = ByteArrayOutputStream()

                while (true) {
                    val pkt = readPacket()
                    when (pkt.cmd) {
                        CMD_OKAY -> {
                            if (pkt.arg1 == localId) {
                                remoteId = pkt.arg0
                            }
                        }
                        CMD_WRTE -> {
                            if (pkt.arg1 == localId) {
                                if (remoteId == 0) remoteId = pkt.arg0
                                out.write(pkt.payload)
                                sendPacket(CMD_OKAY, localId, remoteId, ByteArray(0))
                            }
                        }
                        CMD_CLSE -> {
                            if (pkt.arg1 == localId) {
                                if (remoteId != 0) {
                                    sendPacket(CMD_CLSE, localId, remoteId, ByteArray(0))
                                }
                                break
                            }
                        }
                    }
                }
                out.toByteArray()
            } catch (e: Exception) {
                closeLocked()
                _state.value = AdbState.DISCONNECTED
                _lastError.value = e.message
                null
            }
        }
    }

    suspend fun pushFile(source: InputStream, remotePath: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (_state.value != AdbState.CONNECTED || socket?.isClosed != false) {
                if (!connectLocked()) return@withContext false
            }
            try {
                socket?.soTimeout = 60000
                val localId = localIdCounter.getAndIncrement()
                sendPacket(CMD_OPEN, localId, 0, "sync:\u0000".toByteArray(Charsets.UTF_8))

                val openReply = readUntilForStream(localId, CMD_OKAY)
                val remoteId = openReply.arg0

                val sendSpec = "$remotePath,0644".toByteArray(Charsets.UTF_8)
                writeSyncChunk(localId, remoteId, syncHeader("SEND", sendSpec.size) + sendSpec)

                val buf = ByteArray(minOf(65536, maxPayload - 16))
                while (true) {
                    val n = source.read(buf)
                    if (n <= 0) break
                    val chunk = ByteArray(8 + n)
                    System.arraycopy(syncHeader("DATA", n), 0, chunk, 0, 8)
                    System.arraycopy(buf, 0, chunk, 8, n)
                    writeSyncChunk(localId, remoteId, chunk)
                }

                val mtime = (System.currentTimeMillis() / 1000L).toInt()
                writeSyncChunk(localId, remoteId, syncHeader("DONE", mtime))

                val syncResp = readSyncResponse(localId, remoteId)
                writeSyncChunk(localId, remoteId, syncHeader("QUIT", 0))
                sendPacket(CMD_CLSE, localId, remoteId, ByteArray(0))

                while (true) {
                    val pkt = readPacket()
                    if (pkt.cmd == CMD_CLSE && pkt.arg1 == localId) break
                }

                syncResp
            } catch (e: Exception) {
                closeLocked()
                _state.value = AdbState.DISCONNECTED
                _lastError.value = e.message
                false
            }
        }
    }

    private fun writeSyncChunk(localId: Int, remoteId: Int, data: ByteArray) {
        var offset = 0
        while (offset < data.size) {
            val len = minOf(maxPayload, data.size - offset)
            val slice = data.copyOfRange(offset, offset + len)
            sendPacket(CMD_WRTE, localId, remoteId, slice)
            readUntilForStream(localId, CMD_OKAY)
            offset += len
        }
    }

    private fun readSyncResponse(localId: Int, remoteId: Int): Boolean {
        while (true) {
            val pkt = readPacket()
            if (pkt.cmd == CMD_WRTE && pkt.arg1 == localId) {
                sendPacket(CMD_OKAY, localId, remoteId, ByteArray(0))
                if (pkt.payload.size >= 4) {
                    val tag = String(pkt.payload, 0, 4, Charsets.US_ASCII)
                    return tag == "OKAY"
                }
                return false
            }
            if (pkt.cmd == CMD_CLSE && pkt.arg1 == localId) return false
        }
    }

    private fun readUntilForStream(localId: Int, expectedCmd: Int): Packet {
        while (true) {
            val pkt = readPacket()
            if (pkt.arg1 == localId && pkt.cmd == expectedCmd) return pkt
            if (pkt.arg1 == localId && pkt.cmd == CMD_CLSE) {
                throw IllegalStateException("Stream closed unexpectedly")
            }
        }
    }

    private fun syncHeader(tag: String, value: Int): ByteArray {
        val buf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(tag.toByteArray(Charsets.US_ASCII))
        buf.putInt(value)
        return buf.array()
    }

    private fun sendPacket(cmd: Int, arg0: Int, arg1: Int, payload: ByteArray) {
        val out = output ?: throw IllegalStateException("No output stream")
        sendRawPacket(out, cmd, arg0, arg1, payload)
    }

    private fun readPacket(): Packet {
        val inp = input ?: throw IllegalStateException("No input stream")
        return readRawPacket(inp)
    }

    private fun sendRawPacket(out: OutputStream, cmd: Int, arg0: Int, arg1: Int, payload: ByteArray) {
        var sum = 0
        for (b in payload) {
            sum += (b.toInt() and 0xFF)
        }
        val header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(cmd)
        header.putInt(arg0)
        header.putInt(arg1)
        header.putInt(payload.size)
        header.putInt(sum)
        header.putInt(cmd xor -1)

        synchronized(out) {
            out.write(header.array())
            if (payload.isNotEmpty()) {
                out.write(payload)
            }
            out.flush()
        }
    }

    private fun readRawPacket(inp: DataInputStream): Packet {
        val hdrBytes = ByteArray(24)
        inp.readFully(hdrBytes)
        val hdr = ByteBuffer.wrap(hdrBytes).order(ByteOrder.LITTLE_ENDIAN)
        val cmd = hdr.int
        val arg0 = hdr.int
        val arg1 = hdr.int
        val len = hdr.int
        hdr.int
        hdr.int
        val payload = ByteArray(len)
        if (len > 0) {
            inp.readFully(payload)
        }
        return Packet(cmd, arg0, arg1, payload)
    }

    private fun closeLocked() {
        try { input?.close() } catch (_: Exception) {}
        try { output?.close() } catch (_: Exception) {}
        try { socket?.close() } catch (_: Exception) {}
        input = null
        output = null
        socket = null
    }

    private data class Packet(
        val cmd: Int,
        val arg0: Int,
        val arg1: Int,
        val payload: ByteArray
    )

    companion object {
        private const val CMD_CNXN = 0x4e584e43
        private const val CMD_AUTH = 0x48545541
        private const val CMD_OPEN = 0x4e45504f
        private const val CMD_OKAY = 0x59414b4f
        private const val CMD_WRTE = 0x45545257
        private const val CMD_CLSE = 0x45534c43

        private const val AUTH_TOKEN = 1
        private const val AUTH_SIGNATURE = 2
        private const val AUTH_RSAPUBLICKEY = 3
    }
}
