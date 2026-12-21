package ru.consumo.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.consumo.app.ui.theme.ConsumoColors

/** Grid height: 4 rows of 38dp + spacing + padding. */
private val EmojiGridMaxHeight = 172.dp

@Composable
fun EmojiPicker(selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val currentGroup = remember(selected) { EmojiCatalog.groupOf(selected) }
    var activeGroup by remember(selected) { mutableStateOf(currentGroup) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ConsumoColors.ReadoutBackground, RoundedCornerShape(4.dp))
                .border(1.dp, ConsumoColors.Signal, RoundedCornerShape(4.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(selected, fontSize = 18.sp)
            Text(s("selected_group") + activeGroup, color = ConsumoColors.TextSecondary, fontSize = 10.sp, maxLines = 1, modifier = Modifier.weight(1f))
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            EmojiCatalog.groups.chunked(3).forEach { rowGroups ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    rowGroups.forEach { group ->
                        val active = group.title == activeGroup
                        val title = s("emoji_g" + EmojiCatalog.groups.indexOf(group))
                        Text(
                            title,
                            color = if (active) ConsumoColors.Nixie else ConsumoColors.TextSecondary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (active) Color(0x29E85D2A) else ConsumoColors.ReadoutBackground)
                                .border(1.dp, if (active) ConsumoColors.Signal else ConsumoColors.Border, RoundedCornerShape(4.dp))
                                .clickable { activeGroup = group.title }
                                .padding(vertical = 4.dp, horizontal = 2.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        val activeEmojis = remember(activeGroup) {
            EmojiCatalog.groups.firstOrNull { it.title == activeGroup }?.emojis.orEmpty()
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(8),
            modifier = Modifier
                .fillMaxWidth()
                .height(EmojiGridMaxHeight)
                .background(ConsumoColors.ReadoutBackground, RoundedCornerShape(4.dp))
                .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(activeEmojis) { emoji ->
                val active = emoji == selected
                Box(
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (active) Color(0x29E85D2A) else Color.Transparent)
                        .border(1.dp, if (active) ConsumoColors.Signal else Color.Transparent, RoundedCornerShape(4.dp))
                        .clickable { onSelect(emoji) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(emoji, fontSize = 20.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}