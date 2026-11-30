package us.chongxi.cirrus.ui

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import us.chongxi.cirrus.R
import us.chongxi.cirrus.api.DriveItem

/** App icon set drawn as vectors so the app does not depend on the large extended icon artifact. */
internal object CirrusIcons {
    private fun vector(name: String, path: String): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .apply { addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black)) }
        .build()

    val Folder = vector("Folder",
        "M10 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2h-8l-2-2z")
    val File = vector("File",
        "M6 2c-1.1 0-1.99.9-1.99 2L4 20c0 1.1.89 2 1.99 2H18c1.1 0 2-.9 2-2V8l-6-6H6zm7 7V3.5L18.5 9H13z")
    val Image = vector("Image",
        "M21 19V5c0-1.1-.9-2-2-2H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2zM8.5 13.5l2.5 3.01L14.5 12l4.5 6H5l3.5-4.5z")
    val Movie = vector("Movie",
        "M18 4l2 4h-3l-2-4h-2l2 4h-3l-2-4H8l2 4H7L5 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V4h-4z")
    val Audio = vector("Audio",
        "M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z")
    val Table = vector("Table",
        "M10 10.02h5V21h-5zM17 21h3c1.1 0 2-.9 2-2v-9h-5v11zM20 3H5c-1.1 0-2 .9-2 2v3h19V5c0-1.1-.9-2-2-2zM3 19c0 1.1.9 2 2 2h3V10H3v9z")
    val Slideshow = vector("Slideshow",
        "M10 8v8l5-4-5-4zm9-5H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2z")
    val Archive = vector("Archive",
        "M20.54 5.23l-1.39-1.68C18.88 3.21 18.47 3 18 3H6c-.47 0-.88.21-1.16.55L3.46 5.23C3.17 5.57 3 6.02 3 6.5V19c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V6.5c0-.48-.17-.93-.46-1.27zM12 17.5L6.5 12H10v-2h4v2h3.5L12 17.5zM5.12 5l.81-1h12l.94 1H5.12z")
    val Code = vector("Code",
        "M9.4 16.6L4.8 12l4.6-4.6L8 6l-6 6 6 6 1.4-1.4zm5.2 0l4.6-4.6-4.6-4.6L16 6l6 6-6 6-1.4-1.4z")
    val Cloud = vector("Cloud",
        "M19.35 10.04C18.67 6.59 15.64 4 12 4 9.11 4 6.6 5.64 5.35 8.04 2.34 8.36 0 10.91 0 14c0 3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96z")
    val Upload = vector("Upload", "M9 16h6v-6h4l-7-7-7 7h4zm-4 2h14v2H5z")
    val Download = vector("Download", "M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z")
    val NewFolder = vector("NewFolder",
        "M20 6h-8l-2-2H4c-1.11 0-1.99.89-1.99 2L2 18c0 1.11.89 2 2 2h16c1.11 0 2-.89 2-2V8c0-1.11-.89-2-2-2zm-1 8h-3v3h-2v-3h-3v-2h3V9h2v3h3v2z")
    val Sort = vector("Sort", "M3 18h6v-2H3v2zM3 6v2h18V6H3zm0 7h12v-2H3v2z")
    val ChevronRight = vector("ChevronRight", "M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z")
    val Move = vector("Move",
        "M20 6h-8l-2-2H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2zm-6 10h-2v2h-2v-2H8v-2h2v-2h2v2h2v2z")
    val Visibility = vector("Visibility",
        "M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-11-7.5zM12 17c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3-1.34-3-3-3z")
    val VisibilityOff = vector("VisibilityOff",
        "M12 7c2.76 0 5 2.24 5 5 0 .65-.13 1.26-.36 1.83l2.92 2.92c1.51-1.26 2.7-2.89 3.43-4.75-1.73-4.39-6-7.5-11-7.5-1.4 0-2.74.25-3.98.7l2.16 2.16C10.74 7.13 11.35 7 12 7zM2 4.27l2.28 2.28.46.46C3.08 8.3 1.78 10.02 1 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.84l.42.42L19.73 22 21 20.73 3.27 3 2 4.27zM7.53 9.8l1.55 1.55c-.05.21-.08.43-.08.65 0 1.66 1.34 3 3 3 .22 0 .44-.03.65-.08l1.55 1.55c-.67.33-1.41.53-2.2.53-2.76 0-5-2.24-5-5 0-.79.2-1.53.53-2.2zm4.31-.78l3.15 3.15.02-.16c0-1.66-1.34-3-3-3l-.17.01z")
    val Person = vector("Person",
        "M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z")
}

internal enum class FileKind(@StringRes val labelRes: Int) {
    FOLDER(R.string.file_kind_folder),
    IMAGE(R.string.file_kind_image),
    VIDEO(R.string.file_kind_video),
    AUDIO(R.string.file_kind_audio),
    PDF(R.string.file_kind_pdf),
    DOCUMENT(R.string.file_kind_document),
    SPREADSHEET(R.string.file_kind_spreadsheet),
    PRESENTATION(R.string.file_kind_presentation),
    ARCHIVE(R.string.file_kind_archive),
    CODE(R.string.file_kind_code),
    TEXT(R.string.file_kind_text),
    OTHER(R.string.file_kind_other),
}

internal fun DriveItem.kind(): FileKind {
    if (folder) return FileKind.FOLDER
    val ext = (extension ?: name.substringAfterLast('.', "")).lowercase()
    return when (ext) {
        "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "svg", "tif", "tiff", "raw", "dng" -> FileKind.IMAGE
        "mp4", "mov", "m4v", "avi", "mkv", "webm", "3gp", "wmv", "flv" -> FileKind.VIDEO
        "mp3", "m4a", "aac", "wav", "flac", "aiff", "ogg", "opus", "wma" -> FileKind.AUDIO
        "pdf" -> FileKind.PDF
        "doc", "docx", "pages", "rtf", "odt", "epub" -> FileKind.DOCUMENT
        "xls", "xlsx", "numbers", "csv", "ods" -> FileKind.SPREADSHEET
        "ppt", "pptx", "key", "odp" -> FileKind.PRESENTATION
        "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz" -> FileKind.ARCHIVE
        "kt", "java", "py", "js", "ts", "json", "xml", "html", "css", "sh", "c", "cpp", "h",
        "swift", "rb", "go", "rs", "yaml", "yml", "toml", "gradle", "sql" -> FileKind.CODE
        "txt", "md", "log", "ini", "conf", "cfg" -> FileKind.TEXT
        else -> FileKind.OTHER
    }
}

/**
 * File kinds fall into four visual tiers instead of twelve competing hues, so the list reads as a
 * hierarchy: folders lead, media follows, documents recede, everything else stays neutral.
 * Both colors are theme roles, so they follow light/dark and wallpaper colors automatically.
 */
@Composable
internal fun FileKind.containerColor(): Color = when (this) {
    FileKind.FOLDER -> MaterialTheme.colorScheme.primaryContainer
    FileKind.IMAGE, FileKind.VIDEO -> MaterialTheme.colorScheme.tertiaryContainer
    FileKind.AUDIO, FileKind.PDF, FileKind.DOCUMENT, FileKind.PRESENTATION ->
        MaterialTheme.colorScheme.secondaryContainer
    FileKind.SPREADSHEET, FileKind.ARCHIVE, FileKind.CODE, FileKind.TEXT, FileKind.OTHER ->
        MaterialTheme.colorScheme.surfaceContainerHighest
}

@Composable
internal fun FileKind.contentColor(): Color = when (this) {
    FileKind.FOLDER -> MaterialTheme.colorScheme.onPrimaryContainer
    FileKind.IMAGE, FileKind.VIDEO -> MaterialTheme.colorScheme.onTertiaryContainer
    FileKind.AUDIO, FileKind.PDF, FileKind.DOCUMENT, FileKind.PRESENTATION ->
        MaterialTheme.colorScheme.onSecondaryContainer
    FileKind.SPREADSHEET, FileKind.ARCHIVE, FileKind.CODE, FileKind.TEXT, FileKind.OTHER ->
        MaterialTheme.colorScheme.onSurfaceVariant
}

internal fun FileKind.icon(): ImageVector = when (this) {
    FileKind.FOLDER -> CirrusIcons.Folder
    FileKind.IMAGE -> CirrusIcons.Image
    FileKind.VIDEO -> CirrusIcons.Movie
    FileKind.AUDIO -> CirrusIcons.Audio
    FileKind.PDF, FileKind.DOCUMENT -> CirrusIcons.File
    FileKind.SPREADSHEET -> CirrusIcons.Table
    FileKind.PRESENTATION -> CirrusIcons.Slideshow
    FileKind.ARCHIVE -> CirrusIcons.Archive
    FileKind.CODE -> CirrusIcons.Code
    FileKind.TEXT, FileKind.OTHER -> CirrusIcons.File
}

/**
 * The MIME type to hand to the system viewer, or null when this kind has no useful viewer.
 * Archives are deliberately excluded: opening a zip in a viewer is a dead end.
 */
internal fun DriveItem.previewMime(): String? {
    if (folder) return null
    val ext = (extension ?: name.substringAfterLast('.', "")).lowercase()
    val resolved = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    return when (kind()) {
        FileKind.ARCHIVE, FileKind.OTHER -> null
        FileKind.CODE, FileKind.TEXT -> resolved ?: "text/plain"
        else -> resolved
    }
}

/** "PDF · 2.4 MB · 11月30日" — the compact metadata line shown under a file name. */
internal fun DriveItem.metaLine(context: android.content.Context): String {
    val date = modifiedAt?.let { java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(it)) }
    val label = context.getString(kind().labelRes)
    return if (folder) {
        listOfNotNull(label, date).joinToString(" · ")
    } else {
        val size = size?.let { android.text.format.Formatter.formatShortFileSize(context, it) }
        listOfNotNull(label, size, date).joinToString(" · ")
    }
}
