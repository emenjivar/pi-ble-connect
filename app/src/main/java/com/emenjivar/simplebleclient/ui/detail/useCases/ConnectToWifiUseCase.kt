package com.emenjivar.simplebleclient.ui.detail.useCases

import com.emenjivar.simplebleclient.ble.commands.json.ConnectionStateModel
import com.emenjivar.simplebleclient.ble.commands.json.ReadConnectionState
import com.emenjivar.simplebleclient.ble.commands.json.ResetConnectionState
import com.emenjivar.simplebleclient.ble.commands.json.WifiCredentialsModel
import com.emenjivar.simplebleclient.ble.commands.json.WriteWifiCredentials
import com.emenjivar.simplebleclient.ble.json.ChunkJsonReader
import com.emenjivar.simplebleclient.ble.json.ChunkJsonWriter
import com.emenjivar.simplebleclient.useCases.FlowUseCase
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

@Singleton
class ConnectToWifiUseCase @Inject constructor(
    private val chunkJsonWriter: ChunkJsonWriter,
    private val chunkJsonReader: ChunkJsonReader,
) : FlowUseCase<WifiCredentialsModel, ConnectToWifiUseCase.State> {
    override fun execute(params: WifiCredentialsModel): Flow<State> = flow {
        emit(State.Connecting)

        runCatching {
            chunkJsonWriter.write(WriteWifiCredentials, params)
        }.onFailure {
            emit(State.Error("Failed to sent wifi credentials"))
            return@flow
        }

        val result = withTimeoutOrNull(30.seconds) {
            while (true) {
                val connectionState = runCatching {
                    chunkJsonReader.read<ConnectionStateModel>(
                        readCommand = ReadConnectionState,
                        resetCommand = ResetConnectionState
                    )
                }.getOrNull() ?: run {
                    emit(State.Error("Failed to red network state"))
                    return@withTimeoutOrNull
                }

                when {
                    connectionState.state == "connecting" -> {
                        emit(State.Connecting)
                    }

                    params.ssid == connectionState.ssid && connectionState.state == "connected" -> {
                        // Connection already established, we can stop the listener
                        emit(State.Connected)
                        return@withTimeoutOrNull
                    }

                    params.ssid != connectionState.ssid && connectionState.state == "connected" -> {
                        // Connected to a different network, maybe the initial process failed
                        emit(
                            State.Error(
                                errorMessage = "The connection was establish using a wrong network, we're still trying",
                                recoverable = true
                            )
                        )
                    }

                    connectionState.state == "failed" -> {
                        emit(State.Error(connectionState.errorMessage ?: "Unknown error"))
                        return@withTimeoutOrNull
                    }
                }

                // Prevent to many request
                delay(1.seconds)
            }
        }

        if (result == null) emit(State.Error( "Timeout"))
    }

    sealed class State {
        object Connecting : State()
        object Connected : State()
        class Error(val errorMessage: String, val recoverable: Boolean = false): State()
    }
}