package com.emenjivar.simplebleclient.ui.detail.components

import android.util.Log
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.emenjivar.simplebleclient.R
import com.emenjivar.simplebleclient.ble.commands.json.NetworkModel
import com.emenjivar.simplebleclient.ui.components.PrimaryButton
import com.emenjivar.simplebleclient.ui.theme.SimpleBLEClientTheme
import com.emenjivar.simplebleclient.ui.StateResult
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Stable
fun WifiBottomSheet(
    wifiScanResult: StateResult<List<NetworkModel>>,
    modifier: Modifier = Modifier,
    wifiConnectionState: StateResult<String> = StateResult.Idle,
    sheetState: SheetState = rememberModalBottomSheetState(),
    onConnectWifi: (ssid: String, bssid: String, password: String) -> Unit,
    onDismissRequest: () -> Unit
) {
    val blockDismiss = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
                available.copy(x = 0f)
            override suspend fun onPostFling(consumed: Velocity, available: Velocity) =
                available.copy(x = 0f)
        }
    }

    ModalBottomSheet(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        dragHandle = null,
        onDismissRequest = onDismissRequest,
        sheetState = sheetState
    ) {
        WifiBottomSheetLayout(
            modifier = Modifier
                .fillMaxWidth()
                .nestedScroll(blockDismiss),
            wifiScanResult = wifiScanResult,
            wifiConnectionState = wifiConnectionState,
            onConnectWifi = onConnectWifi,
            onDismissRequest = onDismissRequest
        )
    }
}

@Composable
@Stable
fun WifiBottomSheetLayout(
    wifiScanResult: StateResult<List<NetworkModel>>,
    modifier: Modifier = Modifier,
    wifiConnectionState: StateResult<String> = StateResult.Idle,
    onConnectWifi: (ssid: String, bssid: String, password: String) -> Unit,
    onDismissRequest: () -> Unit
) {
    val pagerState = rememberPagerState { 2 }
    var selectedWifi by remember { mutableStateOf<NetworkModel?>(null) }
    val coroutineScope = rememberCoroutineScope()

    HorizontalPager(
        modifier = modifier.animateContentSize()
            // Disable drag gesture from bottomSheet
            // To prevent conflicts with wifi-list scrolling gestures
            .pointerInput(Unit) {
                detectDragGestures(
                    onDrag = { _, _ -> }
                )
            },
        state = pagerState,
        userScrollEnabled = false,
        verticalAlignment = Alignment.Top
    ) { page ->
        when (page) {
            0 -> {
                SelectWifiLayout(
                    wifiScanResult = wifiScanResult,
                    onNetworkClick = { wifiNetwork ->
                        coroutineScope.launch {
                            selectedWifi = wifiNetwork
                            pagerState.animateScrollToPage(1)
                        }
                    },
                    onCloseClick = onDismissRequest
                )
            }

            1 -> {
                EnterWifiPasswordLayout(
                    ssid = selectedWifi?.ssid.orEmpty(),
                    wifiConnectionState = wifiConnectionState,
                    onBackClick = {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(0)
                            selectedWifi = null
                        }
                    },
                    onConnectClick = { password ->
                        val _selectedWifi = selectedWifi // Just a local copy to enable smart-cast
                        if (_selectedWifi != null) {
                            onConnectWifi(_selectedWifi.ssid, _selectedWifi.bssid, password)
                        } else {
                            Log.wtf("WifiBottomSheet", "the selected wifi is empty, this shouldn't happen")
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectWifiLayout(
    wifiScanResult: StateResult<List<NetworkModel>>,
    modifier: Modifier = Modifier,
    onNetworkClick: (NetworkModel) -> Unit,
    onCloseClick: () -> Unit
) {

    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
            title = {
                Text(
                    // Extra space to align with texts below
                    modifier = Modifier.padding(start = 3.dp),
                    text = "Select Wi-Fi Network",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            actions = {
                IconButton(onClick = onCloseClick) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = null
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(20.dp))

        LazyColumn(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
        ) {
            when (wifiScanResult) {
                StateResult.Loading -> {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.padding(vertical = 20.dp)
                            )
                        }
                    }
                }

                is StateResult.Success -> {
                    val (current, others) = wifiScanResult.data.partition { it.active }

                    if (current.isNotEmpty()) {
                        item {
                            Text(
                                modifier = Modifier.padding(bottom = 8.dp),
                                text = "Current network",
                                style = MaterialTheme.typography.titleSmall
                            )

                            WifiNetworkItem(
                                wifiNetwork = current.first(),
                                onClick = null
                            )
                        }
                    }

                    if (others.isNotEmpty()) {
                        item {
                            Text(
                                modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                                text = "Other networks",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }

                        items(others) { wifiNetwork ->
                            WifiNetworkItem(
                                modifier = Modifier
                                    .padding(bottom = 8.dp),
                                wifiNetwork = wifiNetwork,
                                onClick = {
                                    onNetworkClick(wifiNetwork)
                                }
                            )
                        }
                    }
                }

                StateResult.Idle -> {}

                else -> {}
            }

            item {
                // Extra space for scrolling
                Spacer(modifier = Modifier.height(20.dp))
            }
        }

    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EnterWifiPasswordLayout(
    ssid: String,
    modifier: Modifier = Modifier,
    wifiConnectionState: StateResult<String> = StateResult.Idle,
    onConnectClick: (password: String) -> Unit,
    onBackClick: () -> Unit
) {
    var showPassword by remember { mutableStateOf(false) }
    val passwordState = remember { TextFieldState("") }
    // Recoverable errors are still trying to re-execute a process
    val isConnecting = wifiConnectionState == StateResult.Loading || (wifiConnectionState is StateResult.Error && wifiConnectionState.recoverable)
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
            title = {
                Text(
                    text = "Enter Wi-Fi Password",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            navigationIcon = {
                IconButton(
                    onClick = onBackClick
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = null
                    )
                }
            },
        )

        Column(modifier = Modifier.padding(20.dp)) {
            ConnectedWifiItem(
                modifier = Modifier.fillMaxWidth(),
                ssid = ssid
            )

            if (wifiConnectionState is StateResult.Error) {
                Text(
                    text = wifiConnectionState.message,
                    color = Color.Red
                )
            } else if (wifiConnectionState is StateResult.Success) {
                Text(
                    text = "Connection setup successfully",
                    color = Color.Green
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Password",
                style = MaterialTheme.typography.bodySmall
            )
            BasicSecureTextField(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 10.dp),
                state = passwordState,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                textObfuscationMode = if (showPassword) {
                    TextObfuscationMode.Visible
                } else {
                    TextObfuscationMode.RevealLastTyped
                },
                decorator = { innerTextField ->
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        innerTextField()

                        IconButton(
                            modifier = Modifier.align(Alignment.CenterEnd),
                            onClick = {
                                showPassword = !showPassword
                            }
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (showPassword) R.drawable.ic_eye
                                    else R.drawable.ic_eye_off
                                ),
                                contentDescription = null
                            )
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(20.dp))

            PrimaryButton(
                modifier = Modifier.fillMaxWidth(),
                text = if (isConnecting) "Connecting" else "Connect",
                enabled = !isConnecting,
                icon = R.drawable.ic_wifi,
                onClick = {
                    onConnectClick(passwordState.text.toString())
                }
            )
        }
    }
}

@Composable
private fun WifiNetworkItem(
    wifiNetwork: NetworkModel,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)?
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            disabledContainerColor = MaterialTheme.colorScheme.surface,
            disabledContentColor = MaterialTheme.colorScheme.onSurface
        ),
        modifier = modifier,
        enabled = onClick != null, // Remove the ripple on the non-clickable items
        onClick = onClick ?: {}
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val signalStrength = wifiNetwork.signal
            Icon(
                painter = painterResource(
                    when {
                        signalStrength > 70 -> R.drawable.ic_wifi_signal_5
                        signalStrength > 60 -> R.drawable.ic_wifi_signal_4
                        signalStrength > 50 -> R.drawable.ic_wifi_signal_3
                        signalStrength > 40 -> R.drawable.ic_wifi_signal_2
                        signalStrength > 30 -> R.drawable.ic_wifi_signal_1
                        else -> R.drawable.ic_wifi_signal_0
                    }
                ),
                contentDescription = null
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = wifiNetwork.ssid,
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = "${wifiNetwork.security} - ${wifiNetwork.band}",
                    style = MaterialTheme.typography.labelSmall
                )
            }

            IconButton(
                enabled = onClick != null, // Remove the ripple on the non-clickable items
                colors = IconButtonDefaults.iconButtonColors(
                    disabledContentColor = MaterialTheme.colorScheme.onSurface
                ),
                onClick = onClick ?: {}
            ) {
                Icon(
                    painter = painterResource(
                        id = if(wifiNetwork.active) {
                            R.drawable.ic_check
                        } else {
                            R.drawable.ic_arrow_right
                        }
                    ),
                    contentDescription = null
                )
            }
        }
    }
}

@Composable
private fun ConnectedWifiItem(
    ssid: String,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_wifi),
                contentDescription = null
            )

            Column {
                Text(
                    "Connected to:",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = ssid,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}

@Preview
@Composable
private fun WifiBottomSheetLoadingPreview() {
    SimpleBLEClientTheme {
        WifiBottomSheetLayout(
            wifiScanResult = StateResult.Loading,
            onConnectWifi = { _, _, _ -> },
            onDismissRequest = {}
        )
    }
}

@Preview
@Composable
private fun WifiBottomSheetPreview() {
    SimpleBLEClientTheme {
        WifiBottomSheetLayout(
            wifiScanResult = StateResult.Success(
                data = listOf(
                    NetworkModel(
                        ssid = "Charlie network",
                        bssid="aa:bb:cc:dd:ee",
                        signal = 100,
                        security = "WPA2",
                        channel = 10,
                        active = true
                    ),
                    NetworkModel(ssid = "Office wifi", bssid="aa:bb:cc:dd:ee", signal = 80, security = "WPA2", channel = 10),
                    NetworkModel(ssid = "Second floor", bssid="aa:bb:cc:dd:ee", signal = 60, security = "WPA2", channel = 10),
                    NetworkModel(ssid = "Coffee shop free", bssid="aa:bb:cc:dd:ee", signal = 40, security = "WPA1", channel = 10),
                )
            ),
            onConnectWifi = { _, _, _ -> },
            onDismissRequest = {}
        )
    }
}

@Preview
@Composable
private fun EnterWifiPasswordLayoutPreview() {
    SimpleBLEClientTheme {
        EnterWifiPasswordLayout(
            ssid = "Charlie network",
            onConnectClick = {},
            onBackClick = {}
        )
    }
}