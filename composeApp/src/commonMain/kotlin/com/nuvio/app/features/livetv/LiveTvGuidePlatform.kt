package com.nuvio.app.features.livetv

/** The contents of a gzip file, or null when it is not valid, is larger than [maxBytes] or cannot be read here. */
internal expect fun gunzip(bytes: ByteArray, maxBytes: Int): ByteArray?
