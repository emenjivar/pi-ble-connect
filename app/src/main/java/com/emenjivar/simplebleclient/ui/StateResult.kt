package com.emenjivar.simplebleclient.ui

sealed class StateResult<out T> {
    object Idle : StateResult<Nothing>()
    object Loading : StateResult<Nothing>()
    class Success<out T>(val data: T) : StateResult<T>()
    class Error(val message: String, val recoverable: Boolean = false): StateResult<Nothing>()
}