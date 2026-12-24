package io.github.hamzatadlaoui.socialgraph.ui.documents

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.DocumentStore
import io.github.hamzatadlaoui.socialgraph.ui.AddButton
import io.github.hamzatadlaoui.socialgraph.ui.BigButton
import io.github.hamzatadlaoui.socialgraph.ui.NothingYet
import io.github.hamzatadlaoui.socialgraph.ui.TitleBar

/**
 * The shelf: everything filed, newest first, with a picture of it where there
 * can be one. Any kind of file is allowed - the picker is opened on every MIME
 * type - because a birth certificate and a voice note are the same sort of
 * thing to this app.
 */
@Composable
fun DocumentsScreen(
    viewModel: DocumentsViewModel,
    files: DocumentStore,
    onOpenDocument: (String) -> Unit,
) {
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val failed = stringResource(R.string.document_failed)

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        viewModel.add(uri) { saved ->
            // A file that cannot be copied in has to say so: silence here reads
            // as the button simply not working.
            if (saved == null) {
                if (uri != null) {
                    android.widget.Toast
                        .makeText(context, failed, android.widget.Toast.LENGTH_SHORT)
                        .show()
                }
            } else {
                onOpenDocument(saved.id)
            }
        }
    }

    val add = { picker.launch(arrayOf("*/*")) }

    Scaffold(
        topBar = { TitleBar(stringResource(R.string.tab_files)) },
        floatingActionButton = {
            // On an empty shelf the button is in the middle of it.
            if (!documents.isNullOrEmpty()) {
                AddButton(stringResource(R.string.add_document), Icons.Default.Add, onClick = add)
            }
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (viewModel.adding) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            val shelf = documents ?: return@Column
            val searching = viewModel.query.isNotBlank()
            if (shelf.isEmpty() && !searching) {
                NothingYet(Icons.Default.Folder, stringResource(R.string.no_documents_yet)) {
                    BigButton(stringResource(R.string.add_document), add, icon = Icons.Default.Add, enabled = !viewModel.adding)
                }
                return@Column
            }

            OutlinedTextField(
                value = viewModel.query,
                onValueChange = viewModel::onQueryChange,
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (searching) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Icons.Default.Clear, stringResource(R.string.clear_search))
                        }
                    }
                },
                placeholder = { Text(stringResource(R.string.search_documents)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (shelf.isEmpty()) {
                NothingYet(Icons.Default.Search, stringResource(R.string.no_documents_found))
                return@Column
            }

            // Room for the button to sit without covering the last row.
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp), modifier = Modifier.fillMaxSize()) {
                items(shelf, key = { it.id }) { document ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenDocument(document.id) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        FileThumb(document.fileName, document.mimeType, files, size = 56.dp)
                        Column {
                            Text(
                                text = document.label.ifBlank {
                                    stringResource(R.string.untitled_document)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val size = readableSize(document.sizeBytes)
                            if (size.isNotEmpty()) {
                                Text(
                                    text = size,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
