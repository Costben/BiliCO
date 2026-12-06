package erl.bilico.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.UniformTypeIdentifiers.UTTypePlainText
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
@Composable
actual fun rememberBackupFilePicker(onPicked: (String?) -> Unit): () -> Unit {
    val currentOnPicked by rememberUpdatedState(onPicked)
    val delegate = remember {
        object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(
                controller: UIDocumentPickerViewController,
                didPickDocumentsAtURLs: List<*>,
            ) {
                val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
                if (url == null) {
                    currentOnPicked(null)
                    return
                }
                val accessed = url.startAccessingSecurityScopedResource()
                val text = try {
                    val data = NSData.dataWithContentsOfURL(url)
                    data?.let { NSString.create(data = it, encoding = NSUTF8StringEncoding)?.toString() }
                } finally {
                    if (accessed) url.stopAccessingSecurityScopedResource()
                }
                currentOnPicked(text)
            }

            override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                currentOnPicked(null)
            }
        }
    }
    return {
        dispatch_async(dispatch_get_main_queue()) {
            val picker = UIDocumentPickerViewController(
                forOpeningContentTypes = listOf(UTTypeJSON, UTTypePlainText),
            )
            picker.allowsMultipleSelection = false
            picker.delegate = delegate
            topViewController()?.presentViewController(picker, animated = true, completion = null)
        }
    }
}
