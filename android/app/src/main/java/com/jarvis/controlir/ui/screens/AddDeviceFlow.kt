package com.jarvis.controlir.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jarvis.controlir.ir.IrCatalog
import com.jarvis.controlir.ir.IrCategory
import com.jarvis.controlir.ir.IrCodeset
import com.jarvis.controlir.ir.SavedRemote
import com.jarvis.controlir.ui.components.ColorOsCard
import com.jarvis.controlir.ui.components.IconBadge
import com.jarvis.controlir.ui.components.RepeatableIrSurface
import com.jarvis.controlir.ui.components.categoryAccentColor
import com.jarvis.controlir.ui.components.categoryIcon
import com.jarvis.controlir.ui.theme.LocalColorOs

import androidx.compose.foundation.lazy.grid.GridItemSpan

/**
 * Step 1: Category Picker — ALL 16 IR hardware categories (Oppo + Hidden) + Mega Sweep EVERYTHING.
 */
@Composable
fun CategoryPickerScreen(
    onBack: () -> Unit,
    onSelectCategory: (IrCategory) -> Unit,
    onSelectBrandDirectly: (IrCategory, String) -> Unit,
    onStartMegaSweep: () -> Unit
) {
    val c = LocalColorOs.current
    var globalQuery by remember { mutableStateOf("") }
    val globalMatches = remember(globalQuery) {
        if (globalQuery.trim().length >= 2) IrCatalog.searchBrandsAcrossAllCategories(globalQuery, limit = 40)
        else emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.ink)
            }
            Column {
                Text("Add IR Device", style = MaterialTheme.typography.titleLarge, color = c.ink)
                Text(
                    "All 16 categories · ${IrCatalog.totalBrandCount()}+ brands · ${IrCatalog.totalCodesetCount()}+ codes",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.muted
                )
            }
        }

        // Instant Global Search Bar across ALL 1,780+ brands & all 16 categories
        OutlinedTextField(
            value = globalQuery,
            onValueChange = { globalQuery = it },
            placeholder = { Text("Search ANY brand (White Whale, Canon, LG, Carrier...)") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = c.card,
                unfocusedContainerColor = c.card,
                focusedBorderColor = c.accent,
                unfocusedBorderColor = c.border
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp)
        )

        if (globalQuery.trim().length >= 2) {
            LazyColumn(
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (globalMatches.isEmpty()) {
                    item {
                        ColorOsCard(
                            containerColor = c.accentSoft,
                            borderColor = c.accent.copy(alpha = 0.4f),
                            onClick = onStartMegaSweep
                        ) {
                            Text("No exact brand match for '${globalQuery.trim()}'", style = MaterialTheme.typography.titleMedium, color = c.ink)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Tap to run Sweep EVERYTHING (${IrCatalog.totalUniqueSweepCount()}+ unique real hardware signals) — finds ANY IR device even without a brand name.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.muted
                            )
                        }
                    }
                } else {
                    items(globalMatches, key = { "${it.first.id}:${it.second}" }) { (cat, brand, count) ->
                        val isOem = remember(cat, brand) { IrCatalog.isOemAliasBrand(cat, brand) }
                        ColorOsCard(
                            onClick = { onSelectBrandDirectly(cat, brand) },
                            padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconBadge(categoryIcon(cat), categoryAccentColor(cat), size = 40.dp, iconSize = 20.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(brand, style = MaterialTheme.typography.titleMedium, color = c.ink)
                                    Text(
                                        text = if (isOem) "${cat.displayName} · $count OEM + Universal codes" else "${cat.displayName} · $count hardware codes",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = c.muted
                                    )
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.muted)
                            }
                        }
                    }
                }
            }
            return
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(span = { GridItemSpan(2) }) {
                ColorOsCard(
                    containerColor = c.accentSoft,
                    borderColor = c.accent.copy(alpha = 0.4f),
                    onClick = onStartMegaSweep
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.AutoFixHigh, c.accent, size = 46.dp, iconSize = 24.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sweep EVERYTHING (Any Brand / Any Device)", style = MaterialTheme.typography.titleMedium, color = c.ink)
                            Text("Fires ${IrCatalog.totalUniqueSweepCount()}+ unique hardware signals across all 15 categories until it reacts!", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.accent)
                    }
                }
            }
            items(IrCategory.entries) { cat ->
                val count = remember(cat) { if (cat == IrCategory.RAW) 0 else IrCatalog.brandsForCategory(cat).size }
                val codes = remember(cat) { if (cat == IrCategory.RAW) 0 else IrCatalog.codesetCountForCategory(cat) }
                ColorOsCard(
                    onClick = { onSelectCategory(cat) },
                    padding = PaddingValues(16.dp)
                ) {
                    IconBadge(categoryIcon(cat), categoryAccentColor(cat), size = 44.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(cat.displayName, style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (cat == IrCategory.RAW) "29-Protocol Forge · Pronto Hex" else "$count brands · $codes codes",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.muted
                    )
                }
            }
        }
    }
}

/**
 * Step 2: Brand Picker across ALL global + Egypt/MENA brands (old & new) with fast O(1) scrolling
 * + prominent "I Don't Know the Brand — Exhaustive Auto-Sweep".
 */
@Composable
fun BrandPickerScreen(
    category: IrCategory,
    initialBrand: String? = null,
    onBack: () -> Unit,
    onStartAutoSweep: (IrCategory) -> Unit,
    onStartBrandSweep: (IrCategory, String) -> Unit,
    onTestCodesetButton: (IrCodeset, String) -> Unit,
    onSaveRemote: (SavedRemote) -> Unit
) {
    val c = LocalColorOs.current
    var search by remember { mutableStateOf("") }
    var selectedBrand by remember(category, initialBrand) { mutableStateOf(initialBrand) }

    val allBrands = remember(category) { IrCatalog.brandsForCategory(category) }
    val sweepCount = remember(category) { IrCatalog.sweepCountForCategory(category) }
    val filteredBrands = remember(allBrands, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) allBrands else allBrands.filter { it.lowercase().contains(q) }
    }

    if (selectedBrand != null) {
        BrandVerifyAndSaveScreen(
            category = category,
            brand = selectedBrand!!,
            onBack = {
                if (initialBrand != null) onBack() else selectedBrand = null
            },
            onStartBrandSweep = { onStartBrandSweep(category, selectedBrand!!) },
            onTestButton = onTestCodesetButton,
            onSave = onSaveRemote
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.ink)
            }
            Column {
                Text(category.displayName, style = MaterialTheme.typography.titleLarge, color = c.ink)
                Text("${allBrands.size} global & Egypt brands (old + new) · $sweepCount unique signals", style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Prominent "I Don't Know the Brand — Exhaustive Auto Sweep" Hero Card
            item {
                ColorOsCard(
                    containerColor = c.accentSoft,
                    borderColor = c.accent.copy(alpha = 0.4f),
                    onClick = { onStartAutoSweep(category) }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.AutoFixHigh, c.accent, size = 48.dp, iconSize = 24.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "I Don't Know the Brand — Full Auto-Sweep",
                                style = MaterialTheme.typography.titleMedium,
                                color = c.ink
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Sweeps ALL $sweepCount unique ${category.shortName} hardware codes (Egypt + Global + Universal OEM) with video-style scrub & 1-tap Auto-Save.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.muted
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.accent)
                    }
                }
            }

            // Search Box
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search ${allBrands.size} ${category.shortName} brands (e.g. White Whale, LG...)") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = c.card,
                        unfocusedContainerColor = c.card,
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            items(filteredBrands, key = { it }) { brand ->
                val count = remember(category, brand) { IrCatalog.profileCountForBrand(category, brand) }
                val isOem = remember(category, brand) { IrCatalog.isOemAliasBrand(category, brand) }
                ColorOsCard(
                    onClick = { selectedBrand = brand },
                    padding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(brand, style = MaterialTheme.typography.titleMedium, color = c.ink)
                            Text(
                                text = if (isOem) "Egypt / OEM Multi-Chipset Hardware Pack" else "Verified Real Hardware IR Database",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.muted
                            )
                        }
                        Text(
                            text = if (count > 1) "$count codes" else "1 code",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.accent
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun BrandVerifyAndSaveScreen(
    category: IrCategory,
    brand: String,
    onBack: () -> Unit,
    onStartBrandSweep: () -> Unit,
    onTestButton: (IrCodeset, String) -> Unit,
    onSave: (SavedRemote) -> Unit
) {
    val c = LocalColorOs.current
    val variants = remember(category, brand) { IrCatalog.findCodesets(category, brand) }
    var variantIndex by remember { mutableIntStateOf(0) }
    val current = variants.getOrElse(variantIndex) { variants.first() }

    val defaultRooms = listOf("Living Room", "Bedroom", "Office", "Studio", "Kitchen")
    var room by remember { mutableStateOf("Living Room") }
    var remoteName by remember(brand, room) { mutableStateOf("$room $brand ${category.shortName}") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.ink)
            }
            Column {
                Text("$brand ${category.shortName}", style = MaterialTheme.typography.titleLarge, color = c.ink)
                Text("${variants.size} real hardware profiles · Test or Auto-Sweep", style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
        }

        if (variants.size > 1) {
            ColorOsCard(
                containerColor = c.accentSoft,
                borderColor = c.accent.copy(alpha = 0.35f),
                padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                onClick = onStartBrandSweep
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.AutoFixHigh, c.accent, size = 38.dp, iconSize = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Sweep All ${variants.size} $brand Codes", style = MaterialTheme.typography.titleMedium, color = c.ink)
                        Text("Fires every $brand hardware code with video-style scrub & 1-tap Auto-Save", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.accent)
                }
            }
            Spacer(Modifier.height(10.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(variants.indices.toList()) { idx ->
                    val sel = idx == variantIndex
                    Surface(
                        shape = CircleShape,
                        color = if (sel) c.accent else c.card,
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (sel) c.accent else c.border),
                        modifier = Modifier.clip(CircleShape).clickable { variantIndex = idx }
                    ) {
                        Text(
                            text = "Code ${idx + 1}",
                            color = if (sel) Color.White else c.muted,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        ColorOsCard(modifier = Modifier.fillMaxWidth()) {
            Text(current.variantLabel, style = MaterialTheme.typography.titleMedium, color = c.ink)
            Text(
                text = "${current.protocolLabel} · ${current.availableButtons().size} commands unlocked",
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                category.verifyButtons.forEach { btn ->
                    RepeatableIrSurface(
                        onTrigger = { onTestButton(current, btn) },
                        modifier = Modifier.weight(1f).height(56.dp),
                        containerColor = c.accentSoft,
                        pressedColor = c.accent.copy(alpha = 0.25f),
                        borderColor = c.accent.copy(alpha = 0.35f)
                    ) {
                        Text(
                            text = btn.replace("_", " "),
                            style = MaterialTheme.typography.labelLarge,
                            color = c.accent
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        ColorOsCard(modifier = Modifier.fillMaxWidth()) {
            Text("Room", style = MaterialTheme.typography.labelLarge, color = c.muted)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(defaultRooms) { r ->
                    val sel = r == room
                    Surface(
                        shape = CircleShape,
                        color = if (sel) c.ink else c.cardAlt,
                        modifier = Modifier.clip(CircleShape).clickable {
                            room = r
                            remoteName = "$r $brand ${category.shortName}"
                        }
                    ) {
                        Text(
                            text = r,
                            color = if (sel) c.canvas else c.muted,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = remoteName,
                onValueChange = { remoteName = it },
                label = { Text("Remote Name") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.weight(1f))

        Button(
            onClick = {
                onSave(
                    SavedRemote(
                        id = "rem_${System.currentTimeMillis()}_${current.id}",
                        name = remoteName.trim().ifBlank { "$brand ${category.shortName}" },
                        room = room,
                        category = category,
                        brand = brand,
                        codesetId = current.id
                    )
                )
            },
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.accent),
            modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp).height(56.dp)
        ) {
            Icon(Icons.Rounded.Check, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Save & Unlock Full Remote", style = MaterialTheme.typography.titleMedium, color = Color.White)
        }
    }
}
