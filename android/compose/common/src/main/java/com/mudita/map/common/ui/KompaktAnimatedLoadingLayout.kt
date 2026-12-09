package com.mudita.map.common.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement.Center
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment.Companion.CenterHorizontally
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.mudita.kompakt.commonUi.R
import androidx.compose.ui.unit.dp
import com.mudita.kompakt.commonUi.KompaktTheme
import com.mudita.kompakt.commonUi.KompaktTypography900

@Composable
fun KompaktAnimatedLoadingLayout(
    modifier: Modifier = Modifier,
    @StringRes text: Int,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primaryContainer),
        horizontalAlignment = CenterHorizontally,
        verticalArrangement = Center,
    ) {
        KompaktAnimatedLoader(loaderIconSize = 24.dp)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            modifier = Modifier.padding(horizontal = 16.dp),
            text = stringResource(text),
            textAlign = TextAlign.Center,
            style = KompaktTypography900.labelLarge,
        )
    }
}

@Preview
@Composable
private fun KompaktAnimatedLoadingLayoutPreview() {
    KompaktTheme {
        KompaktAnimatedLoadingLayout(
            text = R.string.loading,
        )
    }
}
