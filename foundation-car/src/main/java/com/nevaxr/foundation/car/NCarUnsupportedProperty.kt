package com.nevaxr.foundation.car

import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** Keeps legacy UI defaults usable while declaring that no real sensor exists. */
class NCarUnsupportedProperty<T>(private val initialValue: T) : NCarStateProperty<T> {
  override val isSupported = false
  override val displayName: String? = null
  override val requiredPermissions: Set<String>? = null
  override suspend fun getProperty(carService: NCarServiceBase): T =
    throw UnsupportedOperationException("This car does not support this property")
  override fun subscribe(carService: NCarServiceBase, rate: NSensorRate) =
    MutableSharedFlow<T>().asSharedFlow()
  override fun subscribeState(carService: NCarServiceBase, rate: NSensorRate) =
    mutableStateOf(initialValue)
  override fun subscribeStateFlow(carService: NCarServiceBase, rate: NSensorRate) =
    MutableStateFlow(initialValue).asStateFlow()
}
