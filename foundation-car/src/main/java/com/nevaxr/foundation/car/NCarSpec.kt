package com.nevaxr.foundation.car

interface NCarSpec {
    val signals: List<NCarSignal<*>> get() = emptyList()
    val specName: String
    fun providers(carService: NCarServiceBase): List<NCarPropertyProvider>
    suspend fun identify(carService: NCarServiceBase): Boolean
}
