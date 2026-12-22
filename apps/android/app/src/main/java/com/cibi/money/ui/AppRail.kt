@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** Width of [AppRail], so the page beside it can start clear of it. */
val RailWidth = 80.dp

/** The tabs on a tablet or unfolded screen: a quiet rail on the leading edge in place of the tab bar. */
@Composable
fun AppRail(
    titles: List<String>,
    icons: List<ImageVector>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Row(Modifier.width(RailWidth).fillMaxHeight()) {
        NavigationRail(containerColor = Color.Transparent, modifier = Modifier.weight(1f)) {
            titles.forEachIndexed { index, title ->
                NavigationRailItem(
                    selected = selected == index,
                    onClick = { onSelect(index) },
                    icon = { Icon(icons[index], contentDescription = null) },
                    label = { Text(title, style = MaterialTheme.typography.labelSmall) },
                    colors =
                        NavigationRailItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = Color.Transparent,
                            unselectedIconColor = Apple.colors.secondaryLabel,
                            unselectedTextColor = Apple.colors.secondaryLabel,
                        ),
                )
            }
        }
        VerticalDivider(thickness = 0.5.dp, color = Apple.colors.separator)
    }
}
