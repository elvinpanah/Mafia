package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R
import com.example.data.model.MafiaRole
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.CitizenMist
import com.example.ui.theme.CommissarBlue
import com.example.ui.theme.CommissarContainer
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.DoctorContainer
import com.example.ui.theme.DoctorEmerald
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LoverContainer
import com.example.ui.theme.LoverRose
import com.example.ui.theme.ManiacContainer
import com.example.ui.theme.ManiacViolet
import com.example.ui.theme.VelvetCrimson

fun MafiaRole.accentColor(): Color = when (this) {
    MafiaRole.DON -> AntiqueGold
    MafiaRole.MAFIA -> VelvetCrimson
    MafiaRole.COMMISSAR -> CommissarBlue
    MafiaRole.DOCTOR -> DoctorEmerald
    MafiaRole.MANIAC -> ManiacViolet
    MafiaRole.LOVER -> LoverRose
    MafiaRole.CITIZEN -> CitizenMist
}

fun MafiaRole.containerColor(): Color = when (this) {
    MafiaRole.DON -> GoldContainer
    MafiaRole.MAFIA -> CrimsonContainer
    MafiaRole.COMMISSAR -> CommissarContainer
    MafiaRole.DOCTOR -> DoctorContainer
    MafiaRole.MANIAC -> ManiacContainer
    MafiaRole.LOVER -> LoverContainer
    MafiaRole.CITIZEN -> ElevatedCard
}

fun MafiaRole.icon(): ImageVector = when (this) {
    MafiaRole.DON -> Icons.Filled.WorkspacePremium
    MafiaRole.MAFIA -> Icons.Filled.Visibility
    MafiaRole.COMMISSAR -> Icons.Filled.Security
    MafiaRole.DOCTOR -> Icons.Filled.LocalHospital
    MafiaRole.MANIAC -> Icons.Filled.Whatshot
    MafiaRole.LOVER -> Icons.Filled.Favorite
    MafiaRole.CITIZEN -> Icons.Filled.Person
}

@DrawableRes
fun MafiaRole.artworkRes(): Int? = when (this) {
    MafiaRole.DON -> R.drawable.img_role_don
    MafiaRole.MAFIA -> R.drawable.img_role_don
    MafiaRole.COMMISSAR -> R.drawable.img_role_commissar
    MafiaRole.DOCTOR -> R.drawable.img_role_doctor
    else -> null
}

fun avatarColorFor(key: String): Color = when (key) {
    "fedora_gold" -> AntiqueGold
    "badge_blue" -> CommissarBlue
    "lantern_emerald" -> DoctorEmerald
    "rose_crimson" -> VelvetCrimson
    "mask_violet" -> ManiacViolet
    "shield_silver" -> CitizenMist
    else -> AntiqueGold
}

fun avatarIconFor(key: String): ImageVector = when (key) {
    "fedora_gold" -> Icons.Filled.WorkspacePremium
    "badge_blue" -> Icons.Filled.Security
    "lantern_emerald" -> Icons.Filled.LocalHospital
    "rose_crimson" -> Icons.Filled.Favorite
    "mask_violet" -> Icons.Filled.Whatshot
    "shield_silver" -> Icons.Filled.AccountBalance
    else -> Icons.Filled.Person
}
