# Large files

**Status:** open

`MediaFile` is a file in the app's cache now, so nothing holds a picked file in memory after the pick. Two
copies remain: the readers load the whole file to write it to the cache (a stream copy would do for the file
picker, which runs no image pipeline), and an upload reads it whole with `readBytes()`. A way to open a
stream from the path would let an upload stream instead. Until then, set `maxFileSizeBytes` on the file
picker — it refuses oversized files before reading them.
