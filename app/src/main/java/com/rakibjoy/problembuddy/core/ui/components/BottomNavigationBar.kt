package com.rakibjoy.problembuddy.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.annotation.DrawableRes
import com.rakibjoy.problembuddy.R
import com.rakibjoy.problembuddy.core.ui.theme.ProblemBuddyTheme
import com.rakibjoy.problembuddy.core.ui.theme.appExtras

/** Primary app tabs surfaced in the bottom nav. */
enum class NavDestination(
    val label: String,
    val icon: ImageVector? = null,
    @DrawableRes val iconRes: Int? = null,
    /** `true` → render via Image without tinting (e.g. full-color app icon). */
    val untinted: Boolean = false,
) {
    Home("Home", icon = Icons.Outlined.Home),
    Recommend("Practice", icon = Icons.Outlined.Code),
    Train("Mentors", icon = Icons.Outlined.PeopleOutline),
    Profile("Profile", icon = Icons.Filled.Person),
}

/**
 * Four-item bottom bar with 12sp labels. Violet soft highlight on
 * the selected item; tertiary text otherwise. Top hairline divider.
 * Pass `selected = null` to render the bar with no highlighted tab (used on
 * screens like Onboarding / Settings that are not part of the main tab set).
 */
@Composable
fun AppBottomBar(
    selected: NavDestination?,
    onSelect: (NavDestination) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val extras = MaterialTheme.appExtras
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            // Paint the colored surface behind the gesture-nav area and then
            // push the tab content above the system nav insets so labels never
            // land under the handle/3-button bar.
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(extras.borderSubtle),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 6.dp),
        ) {
            NavDestination.entries.forEach { dest ->
                val isSelected = dest == selected
                val baseTint = if (isSelected) extras.accentVioletSoft else extras.textTertiary
                val tint = if (enabled) baseTint else baseTint.copy(alpha = 0.35f)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (enabled) Modifier.clickable { onSelect(dest) } else Modifier,
                        )
                        .padding(vertical = 4.dp),
                ) {
                    when {
                        dest.iconRes != null -> {
                            val alpha = if (enabled) 1f else 0.35f
                            androidx.compose.foundation.Image(
                                painter = painterResource(dest.iconRes),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp).alpha(alpha),
                                colorFilter = if (dest.untinted) null else ColorFilter.tint(tint),
                            )
                        }
                        dest.icon != null -> Icon(
                            imageVector = dest.icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = dest.label,
                        fontSize = 12.sp,
                        letterSpacing = 0.sp, // 0.04em @ 9sp
                        color = tint,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AppBottomBarPreview() {
    ProblemBuddyTheme {
        AppBottomBar(selected = NavDestination.Home, onSelect = {})
    }
}
