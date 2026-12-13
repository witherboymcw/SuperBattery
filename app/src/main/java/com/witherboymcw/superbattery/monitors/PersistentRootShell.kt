package com.witherboymcw.superbattery.monitors

import android.os.BatteryManager
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds

data class ShellResult(
    val exitCode: Int,
    val output: String,
) {
    val isSuccess: Boolean get() = (exitCode == 0) && !output.contains("Permission denied", ignoreCase = true)
}

data class SysfsBatteryData(
    val voltageMv: Int,
    val tempC: Float,
    val statusStr: String,
    val statusInt: Int,
    val isCharging: Boolean,
    val capacityInt: Int,
)

object PersistentRootShell {
    private const val TAG = "PersistentRootShell"
    private const val END_DELIMITER = "__END__"
    private val mutex = Mutex()
    private val shellScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var reader: BufferedReader? = null

    private fun ensureShellAlive(): Boolean {
        return try {
            if ((process == null) || !isProcessAlive(process)) {
                cleanupInternal()
                val procBuilder = ProcessBuilder("su")
                procBuilder.redirectErrorStream(true)
                val proc = procBuilder.start()
                process = proc
                writer = BufferedWriter(OutputStreamWriter(proc.outputStream))
                reader = BufferedReader(InputStreamReader(proc.inputStream))
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start persistent su shell", e)
            cleanupInternal()
            false
        }
    }

    private fun isProcessAlive(p: Process?): Boolean {
        p ?: return false
        return try {
            p.exitValue()
            false
        } catch (_: IllegalThreadStateException) {
            true
        }
    }

    private fun cleanupInternal() {
        try {
            writer?.close()
        } catch (_: Exception) {}
        try {
            reader?.close()
        } catch (_: Exception) {}
        process?.let { p ->
            try {
                p.destroy()
                if (!p.waitFor(300, TimeUnit.MILLISECONDS)) {
                    p.destroyForcibly()
                    p.waitFor(200, TimeUnit.MILLISECONDS)
                }
            } catch (_: Exception) {}
        }
        process = null
        writer = null
        reader = null
    }

    suspend fun exec(command: String, timeoutMs: Long = 3000L): ShellResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!ensureShellAlive()) {
                return@withContext ShellResult(-1, "Failed to start su shell")
            }

            val currentWriter = writer ?: return@withContext ShellResult(-1, "Shell writer is null")
            val currentReader = reader ?: return@withContext ShellResult(-1, "Shell reader is null")

            val activeProcess = process ?: return@withContext ShellResult(-1, "Shell is unavailable")
            val isFinished = AtomicBoolean(false)
            val watchdog = shellScope.launch {
                delay((timeoutMs + 300L).milliseconds)
                if (isFinished.compareAndSet(false, true)) {
                    Log.w(TAG, "Watchdog timer triggered for command: $command. Forcing shell cleanup.")
                    // Closing the buffered reader here can wait on readLine's lock forever.
                    // Only interrupt this command's process. The mutex owner closes its streams.
                    try {
                        activeProcess.destroyForcibly()
                    } catch (e: RuntimeException) {
                        Log.w(TAG, "Cannot stop stalled shell", e)
                    }
                }
            }

            try {
                val result = withTimeoutOrNull(timeoutMs.milliseconds) {
                    currentWriter.write("$command 2>&1\n")
                    currentWriter.write($$"echo $$END_DELIMITER$?\n")
                    currentWriter.flush()

                    val outputLines = mutableListOf<String>()
                    var exitCode = -1

                    while (true) {
                        val line = currentReader.readLine() ?: break
                        if (line.startsWith(END_DELIMITER)) {
                            val codeStr = line.substring(END_DELIMITER.length).trim()
                            exitCode = codeStr.toIntOrNull() ?: -1
                            break
                        } else {
                            outputLines.add(line)
                        }
                    }
                    ShellResult(exitCode, outputLines.joinToString("\n"))
                }

                if ((result == null) || !isFinished.compareAndSet(false, true)) {
                    Log.w(TAG, "Command timed out ($timeoutMs ms): $command")
                    cleanupInternal()
                    ShellResult(-1, "Command timed out")
                } else {
                    result
                }
            } catch (cancelled: CancellationException) {
                cleanupInternal()
                throw cancelled
            } catch (e: Exception) {
                Log.w(TAG, "Error executing root command: $command", e)
                cleanupInternal()
                ShellResult(-1, e.message ?: "Execution error")
            } finally {
                isFinished.set(true)
                watchdog.cancel()
            }
        }
    }

    suspend fun readSysfsBattery(timeoutMs: Long = 2000L): SysfsBatteryData? = withContext(Dispatchers.IO) {
        val cmd = "cat /sys/class/power_supply/battery/voltage_now /sys/class/power_supply/battery/temp /sys/class/power_supply/battery/status /sys/class/power_supply/battery/capacity"
        val result = exec(cmd, timeoutMs)
        if (!result.isSuccess) return@withContext null

        val lines = result.output.lines().asSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.size < 3) return@withContext null

        val (voltage, temperature, statusStr) = lines
        val rawVoltage = voltage.toIntOrNull() ?: return@withContext null
        val voltageMv = if (rawVoltage > 100_000) rawVoltage / 1000 else rawVoltage

        val rawTemp = temperature.toFloatOrNull() ?: return@withContext null
        val tempC = rawTemp / 10f

        val isCharging = (statusStr.equals("Charging", ignoreCase = true)) ||
                (statusStr.equals("Full", ignoreCase = true))

        val statusInt = when {
            statusStr.equals("Charging", ignoreCase = true) -> BatteryManager.BATTERY_STATUS_CHARGING
            statusStr.equals("Full", ignoreCase = true) -> BatteryManager.BATTERY_STATUS_FULL
            statusStr.equals("Discharging", ignoreCase = true) -> BatteryManager.BATTERY_STATUS_DISCHARGING
            statusStr.equals("Not charging", ignoreCase = true) -> BatteryManager.BATTERY_STATUS_NOT_CHARGING
            else -> BatteryManager.BATTERY_STATUS_UNKNOWN
        }

        val capacityInt = lines.getOrNull(3)?.toIntOrNull() ?: -1

        SysfsBatteryData(
            voltageMv = voltageMv,
            tempC = tempC,
            statusStr = statusStr,
            statusInt = statusInt,
            isCharging = isCharging,
            capacityInt = capacityInt,
        )
    }

    fun closeAsync() {
        shellScope.launch {
            mutex.withLock { cleanupInternal() }
        }
    }
}
