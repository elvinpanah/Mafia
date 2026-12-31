package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.i18n.GameStrings
import com.example.data.model.AVATAR_KEYS
import com.example.data.model.UserProfile
import com.example.ui.components.avatarColorFor
import com.example.ui.components.avatarIconFor
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.CommissarBlue
import com.example.ui.theme.DoctorEmerald
import com.example.ui.theme.SalonSurface
import com.example.ui.theme.SurfaceStroke
import com.example.ui.theme.VelvetCrimson

@Composable
fun ProfileScreen(
    strings: GameStrings,
    profile: UserProfile?,
    busy: Boolean,
    onSave: (displayName: String, avatarKey: String, preferredLang: String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var displayName by remember { mutableStateOf(profile?.displayName.orEmpty()) }
    var selectedAvatar by remember { mutableStateOf(profile?.avatarKey ?: AVATAR_KEYS.first()) }
    var selectedLang by remember { mutableStateOf(profile?.preferredLang ?: "az") }

    LaunchedEffect(profile?.userId, profile?.displayName, profile?.avatarKey, profile?.preferredLang) {
        if (profile != null) {
            displayName = profile.displayName
            selectedAvatar = profile.avatarKey
            selectedLang = profile.preferredLang
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = strings.navProfile,
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )

            // Stats summary grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatTile(strings.statsGames, "${profile?.gamesPlayed ?: 0}", AntiqueGold, Modifier.weight(1f))
                StatTile(strings.statsWins, "${profile?.gamesWon ?: 0}", DoctorEmerald, Modifier.weight(1f))
                StatTile(strings.statsMafiaWins, "${profile?.mafiaWins ?: 0}", VelvetCrimson, Modifier.weight(1f))
                StatTile(strings.statsCitizenWins, "${profile?.citizenWins ?: 0}", CommissarBlue, Modifier.weight(1f))
            }

            // Profile editor card
            Surface(
                color = SalonSurface,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, SurfaceStroke),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { if (it.length <= 30) displayName = it },
                        label = { Text(strings.profileNickname) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_name_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        AVATAR_KEYS.forEach { key ->
                            val color = avatarColorFor(key)
                            val isSelected = selectedAvatar == key
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) color.copy(alpha = 0.25f) else Color.Transparent)
                                    .clickable { selectedAvatar = key }
                                    .testTag("avatar_option_$key"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(color.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = avatarIconFor(key),
                                        contentDescription = key,
                                        tint = color,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = color,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(14.dp),
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Language,
                            contentDescription = null,
                            tint = AntiqueGold,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(strings.language, style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.weight(1f))
                        FilterChip(
                            selected = selectedLang == "az",
                            onClick = {
                                selectedLang = "az"
                                onSave(displayName.ifBlank { "Oyunçu" }, selectedAvatar, "az")
                            },
                            label = { Text("AZ") },
                            modifier = Modifier.testTag("lang_az_chip"),
                        )
                        FilterChip(
                            selected = selectedLang == "en",
                            onClick = {
                                selectedLang = "en"
                                onSave(displayName.ifBlank { "Player" }, selectedAvatar, "en")
                            },
                            label = { Text("EN") },
                            modifier = Modifier.testTag("lang_en_chip"),
                        )
                    }

                    Button(
                        onClick = { onSave(displayName, selectedAvatar, selectedLang) },
                        enabled = !busy && displayName.trim().isNotEmpty(),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_profile_button"),
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.saveProfile)
                    }
                }
            }

            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = VelvetCrimson),
                border = BorderStroke(1.dp, VelvetCrimson.copy(alpha = 0.5f)),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sign_out_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.signOut)
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = SalonSurface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, SurfaceStroke),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = accent,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
