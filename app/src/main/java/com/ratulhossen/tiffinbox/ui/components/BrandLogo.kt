package com.ratulhossen.tiffinbox.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.ratulhossen.tiffinbox.R

/**
 * The real TiffinBox logo (the store icon, AppIcon/play_store_icon_512.png,
 * copied to res/drawable-nodpi/tiffinbox_logo.jpg) as a rounded tile.
 * Used on Splash, Login and Role Select instead of the old emoji tile.
 * To change the logo, replace that file and keep its name.
 */
@Composable
fun BrandLogo(size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(size * 0.24f)
    Image(
        painter = painterResource(R.drawable.tiffinbox_logo),
        contentDescription = stringResource(R.string.app_name),
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .shadow(size * 0.16f, shape)
            .clip(shape)
    )
}
