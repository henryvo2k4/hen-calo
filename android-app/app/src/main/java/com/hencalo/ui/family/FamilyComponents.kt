package com.hencalo.ui.family

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hencalo.data.remote.FamilyMember
import com.hencalo.ui.theme.NeuCard
import com.hencalo.ui.theme.NeuChip
import com.hencalo.ui.theme.NeuColors
import com.hencalo.ui.theme.neuInset

/**
 * Reusable Neumorphic picker allowing a user to choose which family members
 * shared a meal or workout so their devices automatically receive it in real time.
 *
 * Automatically hides itself when there are no other members in the family.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FamilyMemberSyncPicker(
    otherMembers: List<FamilyMember>,
    selectedUids: Set<String>,
    title: String = "Đồng bộ cùng gia đình",
    subtitle: String? = null,
    compact: Boolean = false,
    onToggleMember: (String) -> Unit,
    onToggleAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (otherMembers.isEmpty()) return

    val allSelected = otherMembers.all { it.uid in selectedUids }

    val content: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = NeuColors.EmeraldDark,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = NeuColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
                if (selectedUids.isNotEmpty()) {
                    Text(
                        text = "+${selectedUids.size} người",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = NeuColors.EmeraldDark,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }

            if (!subtitle.isNullOrBlank() && !compact) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (otherMembers.size > 1) {
                    NeuChip(
                        label = if (allSelected) "✓ Cả nhà" else "Cả nhà",
                        selected = allSelected,
                        onClick = onToggleAll,
                    )
                }
                otherMembers.forEach { member ->
                    val isSelected = member.uid in selectedUids
                    NeuChip(
                        label = if (isSelected) "✓ ${member.name}" else member.name,
                        selected = isSelected,
                        onClick = { onToggleMember(member.uid) },
                    )
                }
            }
        }
    }

    if (compact) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .neuInset(cornerRadius = 14.dp, depth = 2.dp)
                .padding(10.dp),
        ) {
            content()
        }
    } else {
        NeuCard(
            modifier = modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            content()
        }
    }
}
