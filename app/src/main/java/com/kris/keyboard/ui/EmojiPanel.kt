package com.kris.keyboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kris.keyboard.emoji.Emoji
import com.kris.keyboard.emoji.EmojiCategory
import com.kris.keyboard.emoji.EmojiData
import com.kris.keyboard.layout.KeyAction
import com.kris.keyboard.layout.KeySpec
import com.kris.keyboard.layout.KeyStyle
import kotlinx.coroutines.launch

private fun EmojiCategory.icon(): ImageVector = when (this) {
    EmojiCategory.SMILEYS_PEOPLE -> KeyIcons.Smile
    EmojiCategory.ANIMALS -> KeyIcons.Leaf
    EmojiCategory.FOOD -> KeyIcons.Cup
    EmojiCategory.TRAVEL -> KeyIcons.Car
    EmojiCategory.ACTIVITIES -> KeyIcons.Ball
    EmojiCategory.OBJECTS -> KeyIcons.Bulb
    EmojiCategory.SYMBOLS -> KeyIcons.Heart
    EmojiCategory.FLAGS -> KeyIcons.Flag
}

/** The strip while the emoji panel is open: a search button, then recently used emoji (newest first). */
@Composable
fun EmojiTopBar(colors: KeyboardColors, recents: List<String>, onSearch: () -> Unit, onEmoji: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(40.dp).background(colors.letterKey, RoundedCornerShape(50)).neon(RoundedCornerShape(50), -1).testTag("emoji:search")
                .semantics { role = Role.Button; contentDescription = "Search emoji" }
                .clickable(onClick = onSearch),
            contentAlignment = Alignment.Center,
        ) { Icon(KeyIcons.Search, null, tint = colors.text, modifier = Modifier.size(20.dp)) }
        if (recents.isEmpty()) {
            Text("Recent emoji appear here", color = colors.hint, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp))
        } else {
            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                items(recents) { e ->
                    Box(Modifier.size(44.dp).clickable { onEmoji(e) }, contentAlignment = Alignment.Center) {
                        Text(e, fontSize = 26.sp)
                    }
                }
            }
        }
    }
}

private sealed interface Cell {
    data class Header(val title: String) : Cell
    data class Item(val base: String, val tones: List<String>) : Cell
}

/** Emoji grid with category tabs along the bottom; replaces the keys. */
@Composable
fun EmojiPanel(
    data: EmojiData?,
    toneOf: (String) -> String?,
    colors: KeyboardColors,
    height: Dp,
    onEmoji: (String) -> Unit,
    onTone: (base: String, toned: String) -> Unit,
    onDelete: () -> Unit,
    onAbc: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().height(height)) {
        if (data == null) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text("Loading…", color = colors.hint)
            }
            return@Column
        }
        // Flat list of headers and emoji; [starts] maps each tab to its header's index.
        val (cells, starts) = remember(data) {
            val cells = ArrayList<Cell>()
            val starts = LinkedHashMap<EmojiCategory, Int>()
            EmojiCategory.entries.forEach { c ->
                val list: List<Emoji> = data.byCategory(c)
                if (list.isEmpty()) return@forEach
                starts[c] = cells.size
                cells += Cell.Header(c.label)
                list.forEach { cells += Cell.Item(it.char, it.tones) }
            }
            cells to starts
        }
        val grid = rememberLazyGridState()
        val scope = rememberCoroutineScope()
        val current by remember(starts) {
            derivedStateOf { starts.entries.lastOrNull { it.value <= grid.firstVisibleItemIndex }?.key }
        }
        var toneFor by remember { mutableStateOf<Cell.Item?>(null) }

        Box(Modifier.fillMaxWidth().weight(1f)) {
            LazyVerticalGrid(GridCells.Fixed(8), state = grid, modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
                items(
                    count = cells.size,
                    span = { i -> GridItemSpan(if (cells[i] is Cell.Header) maxLineSpan else 1) },
                    contentType = { i -> cells[i]::class },
                ) { i ->
                    when (val c = cells[i]) {
                        is Cell.Header -> Text(
                            c.title, color = colors.hint, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
                        )
                        is Cell.Item -> {
                            val shown = if (c.tones.isEmpty()) c.base else toneOf(c.base) ?: c.base
                            Box(
                                Modifier.height(44.dp).pointerInput(c, shown) {
                                    detectTapGestures(
                                        onTap = { onEmoji(shown) },
                                        onLongPress = { if (c.tones.isNotEmpty()) toneFor = c else onEmoji(shown) },
                                    )
                                },
                                contentAlignment = Alignment.Center,
                            ) { Text(shown, fontSize = 26.sp) }
                        }
                    }
                }
            }
            toneFor?.let { item ->
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable { toneFor = null },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier.background(colors.popup, RoundedCornerShape(14.dp)).padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        (listOf(item.base) + item.tones).forEach { t ->
                            Box(
                                Modifier.size(48.dp).testTag("tone").clickable {
                                    onTone(item.base, t); toneFor = null
                                },
                                contentAlignment = Alignment.Center,
                            ) { Text(t, fontSize = 28.sp) }
                        }
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                Modifier.height(34.dp).background(colors.functionKey, RoundedCornerShape(50)).neon(RoundedCornerShape(50), 4).testTag("emoji:abc")
                    .clickable(onClick = onAbc).padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text("ABC", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            starts.keys.forEach { c ->
                val selected = c == current
                Box(
                    Modifier.size(32.dp)
                        .background(if (selected) colors.functionKey else Color.Transparent, RoundedCornerShape(50))
                        .neon(RoundedCornerShape(50), 4, outline = selected)
                        .testTag("tab:" + c.name)
                        .clickable { scope.launch { grid.scrollToItem(starts.getValue(c)) } },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(c.icon(), c.label,
                        tint = if (selected) colors.text else colors.hint, modifier = Modifier.size(20.dp))
                }
            }
            KeyButton(
                spec = KeySpec("delete", KeyAction.Delete, style = KeyStyle.Function),
                face = KeyFace("delete"),
                colors = colors.copy(functionKey = Color.Transparent),
                modifier = Modifier.width(44.dp).height(36.dp).testTag("emoji:delete"),
                onKey = { if (it == KeyAction.Delete) onDelete() },
                onHaptic = {},
            )
        }
    }
}
