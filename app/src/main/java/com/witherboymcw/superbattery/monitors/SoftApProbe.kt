package com.witherboymcw.superbattery.monitors

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Looper
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/** Root-only entry point for the privileged Wi-Fi callback. Exits when the monitor closes stdin. */
object SoftApProbe {
    @JvmStatic
    fun main(args: Array<String>) {
        try {
            serve()
        } finally {
            // systemMain starts non-daemon threads in this standalone process.
            kotlin.system.exitProcess(0)
        }
    }

    @Suppress("DEPRECATION")
    private fun serve() {
        Looper.prepareMainLooper()
        val thread = Class.forName("android.app.ActivityThread")
        val system = thread.getMethod("systemMain").invoke(null)
        val context = thread.getMethod("getSystemContext").invoke(system) as Context
        val wifi = context.getSystemService(WifiManager::class.java)
        val callback = Class.forName("android.net.wifi.WifiManager\$SoftApCallback")
        val done = CountDownLatch(1)
        val snapshot = java.util.concurrent.atomic.AtomicReference<String>()
        val listener = Proxy.newProxyInstance(callback.classLoader, arrayOf(callback)) { proxy, method, values ->
            when (method.name) {
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === values?.firstOrNull()
                "toString" -> "SoftApProbe"
                "onConnectedClientsChanged" -> {
                    val clients = values?.singleOrNull() as? List<*> ?: return@newProxyInstance null
                    snapshot.set(clients.filterNotNull().joinToString(",") {
                        it.javaClass.getMethod("getMacAddress").invoke(it).toString()
                    })
                    done.countDown()
                    null
                }
                else -> null
            }
        }
        WifiManager::class.java.getMethod("registerSoftApCallback", Executor::class.java, callback)
            .invoke(wifi, Executor { it.run() }, listener)
        if (!done.await(2, TimeUnit.SECONDS)) return
        while (readlnOrNull() == "clients") {
            println("CLIENTS:" + snapshot.get())
            if (System.out.checkError()) break
        }
    }
}
