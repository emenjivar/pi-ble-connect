# Architecture definition
The mobile client follows a defined architecture to keep the code scalable. It is still evolving, this is the current state.

# UI patterns
The `viewModel` exposes the screen state through a `UiState`, a data class held in a `StateFlow`.
The `viewModel` updates it and the `composable` collects it.

The `uiState` doesn't contain functions, the UI calls the `viewModel` functions through callbacks.

## Screens
Every screen has two main composables with the same name, in the same package:
- **High level**: receives the `viewModel`, the navigation callbacks and a `route` when needed. It collects the `uiState` and passes it down with the `viewModel` callbacks.
- **Stable**: receives only the `uiState` and callbacks, with stable parameters as far as possible.

`@Preview` uses the stable version, because it can't create a `viewModel` injected by Hilt.

```kotlin
@Composable
fun DetailScreen(
    route: DetailRoute,
    viewModel: DetailViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    DetailScreen(
        uiState = uiState,
        onConnectDevice = viewModel::connect,
        onDisconnectDevice = viewModel::disconnect,
        onNavigateBack = onNavigateBack
    )
}

@Composable
fun DetailScreen(
    uiState: DetailUiState,
    onConnectDevice: () -> Unit,
    onDisconnectDevice: () -> Unit,
    onNavigateBack: () -> Unit
) {
    ...
}
```

## Single events
We use a `Channel` to send single events from the `viewModel` to the `composable`.
These are actions that should happen once, like showing a toast. In the `uiState`, they could run again after a rotation.

```kotlin
class DetailViewModel : ViewModel() {
    private val _events = Channel<DetailEvents>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()
}

@Composable
fun DetailScreen(viewModel: DetailViewModel) {
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.events.collect { event ->
                when (event) {
                    DetailEvents.WifiConnected -> {
                        Toast.makeText(...).show()
                    }
                }
            }
        }
    }
}
```

# Use cases
The `viewModel` only injects use cases, never `bleClient` or the `chunkJson` classes directly.
Use cases hold the BLE logic, so the `viewModel` is cleaner and each use case is easy to unit test.

They are located in two places:
```
useCases/ <--- base interfaces and shared useCases
ui/
    detail/
        components/
        useCases/ <--- useCases related to this feature
        DetailScreen.kt
```

Every use case implements one of these interfaces:
- `SuspendUseCase`: `execute` is a suspend function that returns a single value
- `FlowUseCase`: `execute` returns a `Flow`, for multiple values over time

# BLE
Commands are placed in the `ble/commands` folder. There are two kinds:
- **Classic**: a single BLE operation, like reading or writing the LED status.
- **JSONChunk**: for JSON that may not fit in a single BLE operation. It's sent in chunks and assembled on the other side.

The **JSONChunk** protocol is defined in [PROTOCOL.md](PROTOCOL.md)

# DI
We use Hilt, there are two ways to provide a dependency:
- **`@Inject constructor`**: for simple classes, like use cases. Add `@Singleton` to share a single instance.
- **`di` modules**: when Hilt can't create the instance by itself, like interfaces (`BleScanner`) or the `BleClient`, which depends on the build flavor.
