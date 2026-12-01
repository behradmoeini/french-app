package app.captef

import okio.FileSystem

/** The device's file system (okio declares it only on platforms that have one). */
expect val SystemFileSystem: FileSystem
