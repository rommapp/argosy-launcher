package com.nendo.argosy.ui.coil

import android.webkit.MimeTypeMap
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.request.Options
import com.nendo.argosy.data.cache.uprightBox3dFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Path.Companion.toOkioPath
import java.io.File

data class UprightBox3dImage(val file: File)

class UprightBox3dFetcher(private val data: UprightBox3dImage) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val file = withContext(Dispatchers.IO) { uprightBox3dFile(data.file) }
        return SourceResult(
            source = ImageSource(file.toOkioPath()),
            mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension),
            dataSource = DataSource.DISK
        )
    }

    class Factory : Fetcher.Factory<UprightBox3dImage> {
        override fun create(data: UprightBox3dImage, options: Options, imageLoader: ImageLoader): Fetcher =
            UprightBox3dFetcher(data)
    }
}

class UprightBox3dKeyer : Keyer<UprightBox3dImage> {
    override fun key(data: UprightBox3dImage, options: Options): String =
        "upright-box3d:${data.file.path}:${data.file.lastModified()}"
}
