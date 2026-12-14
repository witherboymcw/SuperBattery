package com.witherboymcw.superbattery.monitors

import android.os.BatteryManager

/** Power broadcasts reflect the frozen BatteryService state while the level is overridden. */
internal enum class PowerInput(val key: String?) {
    NONE(null), USB("usb"), AC("ac"), WIRELESS("wireless"), DOCK("dock");

    fun commandsAfter(previous: PowerInput?): List<String> {
        if (previous == this) return emptyList()
        if (this == NONE) return listOf(
            "dumpsys battery unplug",
            "dumpsys battery set -f status ${BatteryManager.BATTERY_STATUS_DISCHARGING}",
        )
        return buildList {
            add("dumpsys battery set $key 1")
            // Set the new source first to avoid a spurious disconnect during a handover.
            previous?.key?.let { add("dumpsys battery set $it 0") }
            add("dumpsys battery set -f status ${BatteryManager.BATTERY_STATUS_CHARGING}")
        }
    }

    companion object {
        // Use shell builtins in the persistent session. Missing OEM-specific nodes are optional.
        private const val READ_INPUT = "{ " +
            "for node in wireless/online dock/online ac/online usb/online pc_port/online usb/present battery/status; do " +
                $$"path=/sys/class/power_supply/$node; " +
                $$"if [ -r \"$path\" ] && read -r value < \"$path\"; then echo \"$node=$value\"; fi; " +
            "done; }"

        suspend fun read(): PowerInput? {
            val result = PersistentRootShell.exec(READ_INPUT)
            return if (result.isSuccess) parse(result.output) else null
        }

        fun parse(output: String): PowerInput? {
            val lines = output.lowercase().lineSequence().map { it.trim() }.toSet()
            return when {
                "wireless/online=1" in lines -> WIRELESS
                "dock/online=1" in lines -> DOCK
                "ac/online=1" in lines -> AC
                ("usb/online=1" in lines) || ("pc_port/online=1" in lines) || ("usb/present=1" in lines) -> USB
                ("battery/status=charging" in lines) || ("battery/status=full" in lines) -> USB
                ("battery/status=discharging" in lines) || ("battery/status=not charging" in lines) -> NONE
                ("usb/present=0" in lines) || ("usb/online=0" in lines) -> NONE
                else -> null // Never turn a failed read into an unplug event.
            }
        }
    }
}
