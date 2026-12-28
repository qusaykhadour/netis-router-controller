package com.qusay.netiscontroller.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.ui.components.PlaceholderText

@Composable
fun UsageScreen(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        PlaceholderText(text = stringResource(R.string.usage_placeholder))
    }
}
