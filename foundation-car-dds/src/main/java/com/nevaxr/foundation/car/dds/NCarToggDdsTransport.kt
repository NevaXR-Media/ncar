package com.nevaxr.foundation.car.dds

import android.system.Os
import com.nevaxr.foundation.car.NCarDdsConnection
import com.nevaxr.foundation.car.NCarDdsTransport
import java.util.function.Consumer
import tr.com.togg.jdds.DdsContext

/** CycloneDDS JSON readers on the TOGG vehicle network (eth0). */
object NCarToggDdsTransport : NCarDdsTransport {
    private const val CONFIG =
        "<CycloneDDS><Domain Id=\"any\"><General><NetworkInterfaceAddress>eth0</NetworkInterfaceAddress></General></Domain></CycloneDDS>"

    override fun open(): NCarDdsConnection {
        Os.setenv("CYCLONEDDS_URI", CONFIG, true)
        val context = DdsContext.createDdsJavaContext()
        check(context != 0L) { "DDS context unavailable" }
        return Connection(context)
    }

    private class Connection(private val context: Long) : NCarDdsConnection {
        // Keep each callback reachable while its native reader is open.
        private val readers = mutableMapOf<Long, Consumer<String>>()

        override fun subscribe(topic: String, onJson: (String) -> Unit): Boolean {
            val callback = Consumer<String> { onJson(it) }
            val reader = DdsContext.openDdsJsonReader(context, topic, callback)
            if (reader == 0L) return false
            readers[reader] = callback
            return true
        }

        override fun close() {
            readers.keys.forEach { DdsContext.destroyDdsJsonReader(context, it) }
            readers.clear()
            DdsContext.destroyDdsJavaContext(context)
        }
    }
}
