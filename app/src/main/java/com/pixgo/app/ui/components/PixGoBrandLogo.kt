package com.pixgo.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixgo.app.R

@Composable
fun PixGoWordmarkLogo(
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    width: Dp = 104.dp,
    height: Dp = 32.dp
) {
    Image(
        painter = painterResource(id = R.drawable.home_header_logo),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .width(width)
            .height(height)
    )
}
