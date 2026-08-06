package com.astrag.mobile.web.presentation.network

import androidx.compose.runtime.Composable

/**
 * Platforma özel ağ bağlantı durumunu dinleyen Composable fonksiyon.
 * Cihaz internete bağlıyken true, internet yokken false değerini döner.
 */
@Composable
expect fun rememberIsOnline(): Boolean
