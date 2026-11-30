package us.chongxi.cirrus.transfer

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document

internal data class SafChild(val uri: Uri, val name: String, val directory: Boolean, val size: Long?)

internal class SafTree(private val context: Context, val tree: Uri) {
    private val resolver = context.contentResolver

    val root: Uri
        get() = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    fun displayName(document: Uri): String? = runCatching {
        resolver.query(document, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    fun children(parent: Uri): List<SafChild> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(parent))
        val projection = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
        )
        val cursor = resolver.query(uri, projection, null, null, null)
            ?: throw java.io.IOException("The document provider could not list this folder")
        return cursor.use {
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    val mime = cursor.getString(2)
                    val size = if (cursor.isNull(3)) null else cursor.getLong(3)
                    add(SafChild(DocumentsContract.buildDocumentUriUsingTree(tree, id), name, mime == Document.MIME_TYPE_DIR, size))
                }
            }
        }
    }

    fun createDirectory(parent: Uri, name: String): Uri =
        DocumentsContract.createDocument(resolver, parent, Document.MIME_TYPE_DIR, name)
            ?: throw java.io.IOException("The document provider refused to create a folder")

    fun createFile(parent: Uri, name: String, mime: String): Uri =
        DocumentsContract.createDocument(resolver, parent, mime, name)
            ?: throw java.io.IOException("The document provider refused to create a file")
}
