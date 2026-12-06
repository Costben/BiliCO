package erl.bilico.platform

import androidx.compose.runtime.Composable

@Composable
expect fun rememberBackupFilePicker(onPicked: (String?) -> Unit): () -> Unit
