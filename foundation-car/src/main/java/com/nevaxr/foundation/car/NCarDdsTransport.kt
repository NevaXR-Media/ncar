package com.nevaxr.foundation.car

/**
 * Vehicle DDS bindings are optional and live in `foundation-car-dds`.
 * Pass `NCarToggDdsTransport` to [NCarService.Companion.buildAndroidAutoGeneric] to enable DDS signals;
 * without a transport they stay unavailable and the core SDK ships no native code.
 */
fun interface NCarDdsTransport {
    /** Called on the DDS worker thread. May throw [LinkageError] if the native runtime is missing. */
    fun open(): NCarDdsConnection
}

/** One DDS participant. All calls are made on the same worker thread, [close] last. */
interface NCarDdsConnection {
    /** Returns false if the topic reader could not be opened. [onJson] may run on a native thread. */
    fun subscribe(topic: String, onJson: (String) -> Unit): Boolean
    fun close()
}
