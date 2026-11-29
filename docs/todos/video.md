# Video

**Status:** open

The pickers take images and any file; picking video from the gallery (`PickVisualMedia.VideoOnly`,
`PHPickerFilter.videosFilter`), recording one (`CaptureVideo`, `UIImagePickerController` with
`kUTTypeMovie`), and a size check before the bytes are read (the file picker already does this) belong
together. Video should not be read into memory: `MediaFile` is file-backed now, but the readers still
load a file whole before writing it — see `large-files.md`. Decide when an app needs it (D55).
