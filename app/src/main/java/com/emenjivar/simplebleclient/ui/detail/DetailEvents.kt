package com.emenjivar.simplebleclient.ui.detail

sealed interface DetailEvents {
    data object WifiConnected : DetailEvents
}