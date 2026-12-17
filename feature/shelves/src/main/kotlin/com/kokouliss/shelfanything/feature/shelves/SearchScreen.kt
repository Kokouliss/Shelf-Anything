package com.kokouliss.shelfanything.feature.shelves

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kokouliss.shelfanything.core.domain.model.Item
import com.kokouliss.shelfanything.core.domain.model.MAX_TEXT
import com.kokouliss.shelfanything.core.domain.model.Shelf
import com.kokouliss.shelfanything.core.domain.model.matches
import com.kokouliss.shelfanything.core.ui.component.AppIcon
import com.kokouliss.shelfanything.core.ui.component.AppIcons
import com.kokouliss.shelfanything.core.ui.component.BackButton
import com.kokouliss.shelfanything.core.ui.component.Cover
import com.kokouliss.shelfanything.core.ui.component.EmptyState
import com.kokouliss.shelfanything.core.ui.component.label
import com.kokouliss.shelfanything.core.ui.component.pageWidth
import com.kokouliss.shelfanything.core.ui.theme.ShelfAnythingTheme

@Composable
internal fun SearchRoute(onBack: () -> Unit, onOpenItem: (String) -> Unit, viewModel: ShelvesViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    SearchScreen(items.orEmpty(), onBack, onOpenItem)
}

/** One search box over every shelf. The keyboard is up as the page opens. */
@Composable
internal fun SearchScreen(items: List<Item>, onBack: () -> Unit, onOpenItem: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val title = stringResource(R.string.feature_shelves_search_all)
    Scaffold(
        modifier = Modifier.semantics { paneTitle = title },
        topBar = {
            TopAppBar(
                navigationIcon = { BackButton(onBack) },
                title = {
                    TextField(
                        value = query,
                        onValueChange = { query = it.take(MAX_TEXT) },
                        placeholder = { Text(title) },
                        singleLine = true,
                        trailingIcon = if (query.isEmpty()) null else {
                            { IconButton(onClick = { query = "" }) { AppIcon(AppIcons.Close, stringResource(R.string.feature_shelves_clear)) } }
                        },
                        // Bare text in the bar, as a search bar reads; the bar itself is the box.
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    )
                },
            )
        },
    ) { padding ->
        val shown = if (query.isBlank()) emptyList() else items.filter { it.matches(query) }
        when {
            query.isBlank() -> EmptyState(AppIcons.Search, title, stringResource(R.string.feature_shelves_search_all_body), Modifier.padding(padding))
            shown.isEmpty() -> EmptyState(
                AppIcons.Search,
                stringResource(R.string.feature_shelves_no_match),
                stringResource(R.string.feature_shelves_no_match_body),
                Modifier.padding(padding),
            )
            else -> LazyColumn(Modifier.padding(padding).pageWidth(), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(shown, key = { it.id }) { item -> ResultRow(item, onClick = { onOpenItem(item.id) }) }
            }
        }
    }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
}

/** A small cover, the title, and the creator with the shelf's name. */
@Composable
private fun ResultRow(item: Item, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.feature_shelves_open), onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(item.coverUrl, item.title, Modifier.width(40.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(item.creator, stringResource(item.shelf.label())).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun SearchScreenPreview() {
    ShelfAnythingTheme {
        SearchScreen(
            items = listOf(Item(id = "1", shelf = Shelf.BOOKS, title = "Dune", creator = "Frank Herbert", year = 1965, own = true)),
            onBack = {},
            onOpenItem = {},
        )
    }
}
