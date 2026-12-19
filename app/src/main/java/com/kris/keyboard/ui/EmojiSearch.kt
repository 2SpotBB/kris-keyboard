package com.kris.keyboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shown above the letter keys while searching: the query with a back key, then a row of results. */
@Composable
fun EmojiSearchBar(
    query: String,
    results: List<String>,
    colors: KeyboardColors,
    onEmoji: (String) -> Unit,
    onBack: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth().height(40.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier.size(38.dp).background(colors.functionKey, RoundedCornerShape(50)).neon(RoundedCornerShape(50), -1).testTag("emoji:back").clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { Icon(KeyIcons.Smile, "Back to emoji", tint = colors.text, modifier = Modifier.size(20.dp)) }
            Row(
                Modifier.weight(1f).height(38.dp).background(colors.letterKey, RoundedCornerShape(50)).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(KeyIcons.Search, null, tint = colors.hint, modifier = Modifier.size(18.dp))
                if (query.isEmpty()) Text("Search emoji · ค้นหา", color = colors.hint, fontSize = 14.sp)
                else Text(query, color = colors.text, fontSize = 15.sp, maxLines = 1)
                Box(Modifier.width(2.dp).height(18.dp).background(colors.text))
            }
        }
        Box(Modifier.fillMaxWidth().height(46.dp), contentAlignment = Alignment.CenterStart) {
            when {
                query.isBlank() -> Text("Type a word in English or Thai", color = colors.hint, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
                results.isEmpty() -> Text("No emoji found", color = colors.hint, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
                else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(results) { e ->
                        Box(Modifier.size(46.dp).clickable { onEmoji(e) }, contentAlignment = Alignment.Center) {
                            Text(e, fontSize = 28.sp)
                        }
                    }
                }
            }
        }
    }
}
