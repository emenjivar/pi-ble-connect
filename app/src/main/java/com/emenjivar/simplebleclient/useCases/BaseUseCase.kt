package com.emenjivar.simplebleclient.useCases

import kotlinx.coroutines.flow.Flow

interface SuspendUseCase<in T, out V> {
    suspend fun execute(params: T): V
}

// Simple extension to add a default unit parameter
suspend fun <V> SuspendUseCase<Unit, V>.execute(): V = execute(Unit)

interface FlowUseCase<in T, out V> {
    fun execute(params: T): Flow<V>
}