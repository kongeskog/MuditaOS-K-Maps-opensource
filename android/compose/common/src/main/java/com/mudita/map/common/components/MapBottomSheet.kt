package com.mudita.map.common.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mudita.kompakt.commonUi.KompaktTypography500
import com.mudita.kompakt.commonUi.KompaktTypography900
import com.mudita.kompakt.commonUi.colorBlack
import com.mudita.kompakt.commonUi.colorWhite
import com.mudita.kompakt.commonUi.components.KompaktIconButton
import com.mudita.kompakt.commonUi.components.button.KompaktPrimaryButton
import com.mudita.kompakt.commonUi.components.button.KompaktSecondaryButton
import com.mudita.map.common.R
import com.mudita.map.common.ui.dividerThicknessMedium
import com.mudita.map.common.ui.iconSize

/**
 * A bottom sheet with modal-like UI. Allows the map bottom buttons to be rendered above it.
 * If you need a standard modal that can cover any UI elements, use
 * [com.mudita.kompakt.commonUi.components.modal.KompaktModal] instead.
 */
@Composable
fun MapBottomSheet(
    title: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    description: String? = null,
    onCloseClick: (() -> Unit)? = null,
    actions: (@Composable ColumnScope.() -> Unit)? = null,
) {
    SheetContainer(
        modifier = modifier,
        innerModifier = Modifier
            .padding(start = 12.dp, end = 12.dp, top = 21.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Icon(
                modifier = Modifier
                    .padding(bottom = 12.dp)
                    .size(28.dp),
                painter = painterResource(id = icon),
                contentDescription = null,
            )
        }
        Row {
            Text(
                text = title,
                textAlign = if (icon != null) TextAlign.Center else TextAlign.Start,
                style = KompaktTypography900.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (onCloseClick != null) {
                KompaktIconButton(
                    iconResId = R.drawable.ic_cancel,
                    iconSize = iconSize,
                    onClick = onCloseClick,
                    touchAreaPadding = PaddingValues(start = 8.dp),
                )

            }
        }
        if (description != null) {
            Text(
                text = description,
                textAlign = if (icon != null) TextAlign.Center else TextAlign.Start,
                style = KompaktTypography500.bodyMedium,
                modifier = Modifier
                    .padding(top = 9.dp)
                    .fillMaxWidth()
            )
        }
        if (actions != null) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp),
                content = actions,
            )
        } else {
            Spacer(modifier = Modifier.height(11.dp))
        }
    }
}

/**
 * A bottom sheet for displaying custom content. Allows the map bottom buttons to be rendered
 * above it. If you need a standard modal that can cover any UI elements, use
 * [com.mudita.kompakt.commonUi.components.modal.KompaktModal] instead.
 */
@Composable
fun MapBottomSheet(
    modifier: Modifier = Modifier,
    innerModifier: Modifier = Modifier,
    customContent: @Composable ColumnScope.() -> Unit,
) {
    SheetContainer(
        modifier = modifier,
        innerModifier = innerModifier,
        horizontalAlignment = Alignment.Start,
    ) {
        customContent()
    }
}

@Composable
private fun SheetContainer(
    modifier: Modifier = Modifier,
    innerModifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    horizontalAlignment = horizontalAlignment,
    modifier = modifier
        .clickable(enabled = false) { }
        .fillMaxWidth()
        .background(colorWhite)
        .padding(top = dividerThicknessMedium)
        .background(colorBlack)
        .padding(top = dividerThicknessMedium)
        .background(colorWhite)
        .then(innerModifier),
    content = content,
)

@Composable
@Preview
fun MapBottomSheetPreview() {
    MapBottomSheet(
        title = "Dialog title",
        description = "Lorem ipsum dolor sit amet."
    ) {
        KompaktPrimaryButton(
            modifier = Modifier.fillMaxWidth(),
            text = "Perform action",
            onClick = {},
        )
        KompaktSecondaryButton(
            modifier = Modifier.fillMaxWidth(),
            text = "Close",
            onClick = {},
        )
    }
}

@Composable
@Preview
fun MapBottomSheetWithIconPreview() {
    MapBottomSheet(
        title = "Dialog title",
        icon = R.drawable.ic_location_pin,
        description = "Lorem ipsum dolor sit amet."
    ) {
        KompaktPrimaryButton(
            modifier = Modifier.fillMaxWidth(),
            text = "Perform action",
            onClick = {},
        )
        KompaktSecondaryButton(
            modifier = Modifier.fillMaxWidth(),
            text = "Close",
            onClick = {},
        )
    }
}

@Composable
@Preview
fun MapBottomSheetWithCloseButtonPreview() {
    MapBottomSheet(
        title = "Very very very long dialog title",
        description = "Lorem ipsum dolor sit amet.",
        onCloseClick = {},
    ) {
        KompaktPrimaryButton(
            modifier = Modifier.fillMaxWidth(),
            text = "Perform action",
            onClick = {},
        )
        KompaktSecondaryButton(
            modifier = Modifier.fillMaxWidth(),
            text = "Close",
            onClick = {},
        )
    }
}

@Composable
@Preview
fun BelowContentCustomDialogPreview() {
    MapBottomSheet {
        Row (
            modifier = Modifier.fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Icon(painterResource(R.drawable.icon_left), contentDescription = null)
            Icon(painterResource(R.drawable.icon_arrived), contentDescription = null)
            Icon(painterResource(R.drawable.icon_right), contentDescription = null)
        }
    }
}
