package com.hencalo.ui.foodsearch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hencalo.core.FoodCatalogItem
import com.hencalo.core.FoodCategory
import com.hencalo.data.local.MealSlot
import com.hencalo.data.remote.FamilyMember
import com.hencalo.ui.MainViewModel
import com.hencalo.ui.family.FamilyMemberSyncPicker
import com.hencalo.ui.theme.NeuButton
import com.hencalo.ui.theme.NeuCard
import com.hencalo.ui.theme.NeuChip
import com.hencalo.ui.theme.NeuColors
import com.hencalo.ui.theme.NeuIconButton
import com.hencalo.ui.theme.NeuTextField
import kotlin.math.roundToInt

@Composable
fun FoodSearchScreen(
    query: String,
    selectedCategory: FoodCategory?,
    results: List<FoodCatalogItem>,
    familyOtherMembers: List<FamilyMember>,
    autoSelectFamilyOnMeal: Boolean,
    onQueryChange: (String) -> Unit,
    onCategorySelect: (FoodCategory?) -> Unit,
    onLogCatalogItem: (FoodCatalogItem, MealSlot, Double, List<String>) -> Unit,
    onLogManualFood: (String, MealSlot, Int, Int, Double, Double, Double, List<String>) -> Unit,
) {
    var pendingItem by remember { mutableStateOf<FoodCatalogItem?>(null) }
    var showManualDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NeuColors.Background)
            .padding(top = 16.dp),
    ) {
        // Header + Search Bar
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Food DB", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Kho món Việt Offline (${results.size} món)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                NeuButton(
                    text = "Tự nhập",
                    icon = Icons.Rounded.Add,
                    onClick = { showManualDialog = true },
                )
            }

            NeuTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = "Tìm: com tam, pho bo, uc ga, whey...",
                leadingIcon = Icons.Rounded.Search,
            )
        }

        Spacer(Modifier.height(10.dp))

        // Category filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NeuChip(
                label = "Tất cả",
                selected = selectedCategory == null,
                onClick = { onCategorySelect(null) },
            )
            FoodCategory.entries.forEach { cat ->
                NeuChip(
                    label = cat.toDisplayLabel(),
                    selected = selectedCategory == cat,
                    onClick = { onCategorySelect(cat) },
                )
            }
        }

        // Astryx Rule: Dense catalog rows grouped cleanly with hairline dividers
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                    if (results.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Không tìm thấy món phù hợp", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Bấm \"Tự nhập\" ở góc trên hoặc chụp ảnh bằng AI Scan nhé.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    } else {
                        Column {
                            results.forEachIndexed { index, food ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { pendingItem = food }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = food.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${food.servingLabel} (${food.servingGrams}g) • P ${food.proteinG.toInt()}  C ${food.carbsG.toInt()}  F ${food.fatG.toInt()}",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "${food.calories} kcal",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                color = NeuColors.TextPrimary,
                                                fontWeight = FontWeight.ExtraBold,
                                            ),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        NeuIconButton(
                                            icon = Icons.Rounded.Add,
                                            contentDescription = "Thêm món",
                                            size = 34.dp,
                                            accent = true,
                                            onClick = { pendingItem = food },
                                        )
                                    }
                                }
                                if (index < results.lastIndex) {
                                    HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingItem?.let { item ->
        LogCatalogItemDialog(
            item = item,
            familyOtherMembers = familyOtherMembers,
            autoSelectFamily = autoSelectFamilyOnMeal,
            onDismiss = { pendingItem = null },
            onConfirm = { slot, servings, selectedFamilyUids ->
                onLogCatalogItem(item, slot, servings, selectedFamilyUids)
                pendingItem = null
            },
        )
    }

    if (showManualDialog) {
        ManualFoodDialog(
            familyOtherMembers = familyOtherMembers,
            autoSelectFamily = autoSelectFamilyOnMeal,
            onDismiss = { showManualDialog = false },
            onConfirm = { name, slot, grams, cal, p, c, f, selectedFamilyUids ->
                onLogManualFood(name, slot, grams, cal, p, c, f, selectedFamilyUids)
                showManualDialog = false
            },
        )
    }
}

@Composable
private fun LogCatalogItemDialog(
    item: FoodCatalogItem,
    familyOtherMembers: List<FamilyMember>,
    autoSelectFamily: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (MealSlot, Double, List<String>) -> Unit,
) {
    var slot by remember { mutableStateOf(MainViewModel.defaultMealSlotForCurrentTime()) }
    var servings by remember { mutableStateOf(1.0) }
    var selectedFamilyUids by remember(familyOtherMembers, autoSelectFamily) {
        mutableStateOf(
            if (autoSelectFamily) familyOtherMembers.map { it.uid }.toSet() else emptySet()
        )
    }
    val presetServings = listOf(0.5, 1.0, 1.5, 2.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = NeuColors.Surface,
        title = { Text(item.name, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Ước tính: ${(item.calories.toDouble() * servings).roundToInt()} kcal • P ${(item.proteinG * servings).roundToInt()}g • C ${(item.carbsG * servings).roundToInt()}g • F ${(item.fatG * servings).roundToInt()}g",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = NeuColors.EmeraldDark,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text("Chọn khẩu phần (${item.servingLabel}):", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presetServings.forEach { s ->
                        NeuChip(
                            label = "${s}x",
                            selected = servings == s,
                            onClick = { servings = s },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Text("Lưu vào bữa:", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MealSlot.entries.forEach { ms ->
                        NeuChip(
                            label = ms.label.removePrefix("Bữa "),
                            selected = slot == ms,
                            onClick = { slot = ms },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                FamilyMemberSyncPicker(
                    otherMembers = familyOtherMembers,
                    selectedUids = selectedFamilyUids,
                    title = "Ăn cùng gia đình",
                    compact = true,
                    onToggleMember = { uid ->
                        selectedFamilyUids = if (uid in selectedFamilyUids) {
                            selectedFamilyUids - uid
                        } else {
                            selectedFamilyUids + uid
                        }
                    },
                    onToggleAll = {
                        val all = familyOtherMembers.map { it.uid }.toSet()
                        selectedFamilyUids = if (selectedFamilyUids.containsAll(all)) emptySet() else all
                    },
                )
            }
        },
        confirmButton = {
            NeuButton(
                text = if (selectedFamilyUids.isNotEmpty()) "Thêm & Sync" else "Thêm",
                accent = true,
                onClick = { onConfirm(slot, servings, selectedFamilyUids.toList()) },
            )
        },
        dismissButton = {
            NeuButton(text = "Hủy", onClick = onDismiss)
        },
    )
}

@Composable
private fun ManualFoodDialog(
    familyOtherMembers: List<FamilyMember>,
    autoSelectFamily: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, MealSlot, Int, Int, Double, Double, Double, List<String>) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var gramsText by remember { mutableStateOf("150") }
    var calText by remember { mutableStateOf("") }
    var pText by remember { mutableStateOf("0") }
    var cText by remember { mutableStateOf("0") }
    var fText by remember { mutableStateOf("0") }
    var slot by remember { mutableStateOf(MainViewModel.defaultMealSlotForCurrentTime()) }
    var selectedFamilyUids by remember(familyOtherMembers, autoSelectFamily) {
        mutableStateOf(
            if (autoSelectFamily) familyOtherMembers.map { it.uid }.toSet() else emptySet()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = NeuColors.Surface,
        title = { Text("Tự nhập món ăn", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NeuTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = "Tên món ăn (vd: Bánh cuốn)",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeuTextField(
                        value = calText,
                        onValueChange = { calText = it.filter { ch -> ch.isDigit() }.take(4) },
                        placeholder = "Calories",
                        suffix = "kcal",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    NeuTextField(
                        value = gramsText,
                        onValueChange = { gramsText = it.filter { ch -> ch.isDigit() }.take(4) },
                        placeholder = "Khối lượng",
                        suffix = "g",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NeuTextField(
                        value = pText,
                        onValueChange = { pText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5) },
                        placeholder = "P",
                        suffix = "g",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    NeuTextField(
                        value = cText,
                        onValueChange = { cText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5) },
                        placeholder = "C",
                        suffix = "g",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    NeuTextField(
                        value = fText,
                        onValueChange = { fText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5) },
                        placeholder = "F",
                        suffix = "g",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MealSlot.entries.forEach { ms ->
                        NeuChip(
                            label = ms.label.removePrefix("Bữa "),
                            selected = slot == ms,
                            onClick = { slot = ms },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                FamilyMemberSyncPicker(
                    otherMembers = familyOtherMembers,
                    selectedUids = selectedFamilyUids,
                    title = "Ăn cùng gia đình",
                    compact = true,
                    onToggleMember = { uid ->
                        selectedFamilyUids = if (uid in selectedFamilyUids) {
                            selectedFamilyUids - uid
                        } else {
                            selectedFamilyUids + uid
                        }
                    },
                    onToggleAll = {
                        val all = familyOtherMembers.map { it.uid }.toSet()
                        selectedFamilyUids = if (selectedFamilyUids.containsAll(all)) emptySet() else all
                    },
                )
            }
        },
        confirmButton = {
            NeuButton(
                text = if (selectedFamilyUids.isNotEmpty()) "Lưu & Sync" else "Lưu",
                accent = true,
                enabled = name.isNotBlank() && (calText.toIntOrNull() ?: 0) > 0,
                onClick = {
                    onConfirm(
                        name,
                        slot,
                        gramsText.toIntOrNull() ?: 100,
                        calText.toIntOrNull() ?: 0,
                        pText.toDoubleOrNull() ?: 0.0,
                        cText.toDoubleOrNull() ?: 0.0,
                        fText.toDoubleOrNull() ?: 0.0,
                        selectedFamilyUids.toList(),
                    )
                },
            )
        },
        dismissButton = {
            NeuButton(text = "Hủy", onClick = onDismiss)
        },
    )
}

private fun FoodCategory.toDisplayLabel(): String = when (this) {
    FoodCategory.VIETNAMESE_DISH -> "Món Việt"
    FoodCategory.RICE_AND_NOODLES -> "Cơm & Bún"
    FoodCategory.PROTEIN -> "Protein"
    FoodCategory.VEGETABLE -> "Rau xanh"
    FoodCategory.FRUIT -> "Trái cây"
    FoodCategory.DRINK -> "Đồ uống"
    FoodCategory.SNACK -> "Snack"
    FoodCategory.DAIRY_AND_GRAINS -> "Sữa & Ngũ cốc"
}
