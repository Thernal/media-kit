package io.thernal.mediakit.media.impl.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import io.thernal.mediakit.media.api.domain.ImageSource
import io.thernal.mediakit.media.api.domain.MimeType
import io.thernal.mediakit.media.api.domain.PickResult
import io.thernal.mediakit.media.api.presentation.CameraAccess
import io.thernal.mediakit.media.api.presentation.FilePicker
import io.thernal.mediakit.media.api.presentation.FilePickerOptions
import io.thernal.mediakit.media.api.presentation.ImagePicker
import io.thernal.mediakit.media.api.presentation.ImagePickerOptions
import io.thernal.mediakit.media.api.presentation.LocalCameraPermission
import io.thernal.mediakit.media.api.presentation.MediaPickerProvider
import kotlinx.coroutines.launch
import platform.Foundation.NSBundle
import platform.Foundation.NSLog
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerViewController
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerSourceType

/**
 * The gallery is PHPicker (no permission), the camera UIImagePickerController, documents and files
 * UIDocumentPickerViewController. UIKit holds delegates weakly, so each is remembered here.
 */
internal object IosMediaPickerProvider : MediaPickerProvider {
    @Composable
    override fun rememberImagePicker(
        options: ImagePickerOptions,
        onResult: (PickResult) -> Unit,
    ): ImagePicker {
        val scope = rememberCoroutineScope()
        val deliver by rememberUpdatedState(onResult)
        val currentOptions by rememberUpdatedState(options)
        val camera = LocalCameraPermission.current.rememberCameraAccess()
        val delegates = remember {
            val imageOptions = { currentOptions }
            val result = { value: PickResult -> deliver(value) }
            ImageDelegates(
                gallery = GalleryDelegate(scope = scope, options = imageOptions, deliver = result),
                camera = CameraDelegate(scope = scope, options = imageOptions, deliver = result),
                documents = DocumentDelegate(scope = scope, deliver = result, imageOptions = imageOptions),
            )
        }
        return remember(camera) {
            ImagePicker { source ->
                val unavailable = { deliver(PickResult.Unavailable) }
                when (source) {
                    ImageSource.Gallery -> presentGallery(
                        delegate = delegates.gallery,
                        maxItems = currentOptions.maxItems,
                        onUnavailable = unavailable,
                    )

                    ImageSource.Documents -> presentImageDocuments(
                        delegate = delegates.documents,
                        onUnavailable = unavailable,
                    )

                    ImageSource.Camera -> scope.launch {
                        presentCamera(
                            delegate = delegates.camera,
                            camera = camera,
                            deliver = { result -> deliver(result) },
                        )
                    }
                }
            }
        }
    }

    @Composable
    override fun rememberFilePicker(
        options: FilePickerOptions,
        onResult: (PickResult) -> Unit,
    ): FilePicker {
        val scope = rememberCoroutineScope()
        val deliver by rememberUpdatedState(onResult)
        val currentOptions by rememberUpdatedState(options)
        val delegate = remember {
            DocumentDelegate(
                scope = scope,
                allowedMimeTypes = { currentOptions.mimeTypes },
                maxFileSizeBytes = { currentOptions.maxFileSizeBytes },
                deliver = { deliver(it) },
            )
        }
        return remember {
            FilePicker {
                val picker = UIDocumentPickerViewController(
                    forOpeningContentTypes = contentTypesFor(currentOptions.mimeTypes),
                    asCopy = true,
                )
                picker.delegate = delegate
                PickerPresenter.present(controller = picker, onUnavailable = { deliver(PickResult.Unavailable) })
            }
        }
    }
}

private class ImageDelegates(
    val gallery: GalleryDelegate,
    val camera: CameraDelegate,
    val documents: DocumentDelegate,
)

private fun presentGallery(
    delegate: GalleryDelegate,
    maxItems: Int,
    onUnavailable: () -> Unit,
) {
    val configuration = PHPickerConfiguration().apply {
        selectionLimit = maxItems.toLong()
        filter = PHPickerFilter.imagesFilter()
    }
    val picker = PHPickerViewController(configuration = configuration)
    picker.delegate = delegate
    PickerPresenter.present(controller = picker, onUnavailable = onUnavailable)
}

private fun presentImageDocuments(
    delegate: DocumentDelegate,
    onUnavailable: () -> Unit,
) {
    val picker = UIDocumentPickerViewController(
        forOpeningContentTypes = contentTypesFor(listOf(MimeType.Image.ALL)),
        asCopy = true,
    )
    picker.delegate = delegate
    PickerPresenter.present(controller = picker, onUnavailable = onUnavailable)
}

/**
 * The camera when the device has one, Info.plist explains it, and the permission is (or becomes) granted.
 * iOS ends the app at the first camera request without NSCameraUsageDescription, so a missing one makes
 * the camera unavailable instead, and the log says why.
 */
private suspend fun presentCamera(
    delegate: CameraDelegate,
    camera: CameraAccess,
    deliver: (PickResult) -> Unit,
) {
    val cameraSource = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
    when {
        !UIImagePickerController.isSourceTypeAvailable(cameraSource) -> deliver(PickResult.Unavailable)

        NSBundle.mainBundle.objectForInfoDictionaryKey(CAMERA_USAGE_KEY) == null -> {
            NSLog(MISSING_CAMERA_USAGE)
            deliver(PickResult.Unavailable)
        }

        !camera.isGranted && !camera.request() -> deliver(PickResult.PermissionDenied)

        else -> {
            val picker = UIImagePickerController().apply {
                sourceType = cameraSource
                allowsEditing = false
            }
            picker.delegate = delegate
            PickerPresenter.present(controller = picker, onUnavailable = { deliver(PickResult.Unavailable) })
        }
    }
}

private const val CAMERA_USAGE_KEY = "NSCameraUsageDescription"
private const val MISSING_CAMERA_USAGE = "media-kit: Info.plist has no $CAMERA_USAGE_KEY; the camera is unavailable"
