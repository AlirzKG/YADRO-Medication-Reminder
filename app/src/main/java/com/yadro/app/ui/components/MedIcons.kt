package com.yadro.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.LocalPharmacy
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Vaccines
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.ui.graphics.vector.ImageVector

/** Medication visual identifiers (icon + color) available in the form. */
object MedIcons {

    data class Option(val key: String, val label: String, val icon: ImageVector)

    val options = listOf(
        Option("pill", "قرص", Icons.Outlined.Medication),
        Option("capsule", "کپسول", Icons.Outlined.LocalPharmacy),
        Option("syrup", "شربت", Icons.Outlined.WaterDrop),
        Option("injection", "تزریق", Icons.Outlined.Vaccines),
        Option("drops", "قطره", Icons.Outlined.LocalDrink),
        Option("inhaler", "اسپری", Icons.Outlined.Air),
        Option("cream", "پماد", Icons.Outlined.Spa),
        Option("herbal", "گیاهی", Icons.Outlined.Eco),
    )

    fun icon(key: String): ImageVector =
        options.firstOrNull { it.key == key }?.icon ?: Icons.Outlined.Medication

    fun label(key: String): String =
        options.firstOrNull { it.key == key }?.label ?: "قرص"

    val colorOptions = listOf(
        "#247D5B", // green
        "#527ACB", // blue
        "#8A5BC0", // purple
        "#C75B5B", // red
        "#B77E2D", // amber
        "#3C8E93", // teal
        "#5B7A99", // steel
        "#7A6A55"  // brown
    )
}
