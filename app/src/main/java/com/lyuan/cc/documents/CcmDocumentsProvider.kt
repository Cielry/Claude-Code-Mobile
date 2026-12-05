package com.lyuan.cc.documents

import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.webkit.MimeTypeMap
import com.lyuan.cc.data.TerminalHome
import java.io.File
import java.io.FileNotFoundException

/**
 * 让系统「文件」应用像浏览 Termux 一样浏览 CCM 的主目录。
 * 根目录固定为 files/home，与工作台终端的默认目录一致。
 */
class CcmDocumentsProvider : DocumentsProvider() {

    companion object {
        const val AUTHORITY = "com.lyuan.cc.documents"
        private const val ROOT_ID = "root"

        private val DEFAULT_ROOT_PROJECTION = arrayOf(
            Root.COLUMN_ROOT_ID,
            Root.COLUMN_DOCUMENT_ID,
            Root.COLUMN_TITLE,
            Root.COLUMN_SUMMARY,
            Root.COLUMN_FLAGS,
            Root.COLUMN_MIME_TYPES,
            Root.COLUMN_AVAILABLE_BYTES,
        )

        private val DEFAULT_DOCUMENT_PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS,
        )
    }

    private lateinit var homeDir: File

    override fun onCreate(): Boolean {
        homeDir = TerminalHome.dir(requireNotNull(context))
        return true
    }

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val cursor = MatrixCursor(projection ?: DEFAULT_ROOT_PROJECTION)
        val row = cursor.newRow()
        if (include(projection, Root.COLUMN_ROOT_ID)) row.add(Root.COLUMN_ROOT_ID, ROOT_ID)
        if (include(projection, Root.COLUMN_DOCUMENT_ID)) {
            row.add(Root.COLUMN_DOCUMENT_ID, ROOT_ID)
        }
        if (include(projection, Root.COLUMN_TITLE)) row.add(Root.COLUMN_TITLE, "CCM")
        if (include(projection, Root.COLUMN_SUMMARY)) {
            row.add(Root.COLUMN_SUMMARY, "Claude Code Mobile 主目录")
        }
        if (include(projection, Root.COLUMN_FLAGS)) {
            row.add(
                Root.COLUMN_FLAGS,
                Root.FLAG_LOCAL_ONLY or
                    Root.FLAG_SUPPORTS_CREATE or
                    Root.FLAG_SUPPORTS_IS_CHILD,
            )
        }
        if (include(projection, Root.COLUMN_MIME_TYPES)) {
            row.add(Root.COLUMN_MIME_TYPES, "*/*")
        }
        if (include(projection, Root.COLUMN_AVAILABLE_BYTES)) {
            row.add(Root.COLUMN_AVAILABLE_BYTES, homeDir.usableSpace)
        }
        return cursor
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val cursor = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        addDocumentRow(cursor, getFileForDocId(documentId))
        return cursor
    }

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val cursor = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        val parent = getFileForDocId(parentDocumentId)
        val children = parent.listFiles()
            ?.filter { isInsideHome(it) }
            ?.sortedBy { it.name.lowercase() }
            .orEmpty()
        children.forEach { addDocumentRow(cursor, it) }
        return cursor
    }

    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?,
    ): ParcelFileDescriptor {
        val file = getFileForDocId(documentId)
        if (file.isDirectory) throw FileNotFoundException("目录不能直接打开")
        return ParcelFileDescriptor.open(file, modeToBits(mode))
    }

    override fun createDocument(
        parentDocumentId: String,
        mimeType: String,
        displayName: String,
    ): String {
        val parent = getFileForDocId(parentDocumentId)
        if (!parent.isDirectory) throw FileNotFoundException("父节点不是目录")
        val name = displayName.trim()
        if (name.isEmpty() || name.contains('/') || name.contains('\u0000')) {
            throw FileNotFoundException("文件名无效")
        }
        val target = File(parent, name)
        val created = if (mimeType == Document.MIME_TYPE_DIR) {
            target.mkdir()
        } else {
            target.createNewFile()
        }
        if (!created) throw FileNotFoundException("无法创建 $name")
        return getDocIdForFile(target)
    }

    override fun deleteDocument(documentId: String) {
        val file = getFileForDocId(documentId)
        if (file.canonicalFile == homeDir.canonicalFile) {
            throw FileNotFoundException("不能删除主目录")
        }
        if (!file.deleteRecursively()) throw FileNotFoundException("删除失败")
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        if (documentId == ROOT_ID) throw FileNotFoundException("不能重命名主目录")
        val file = getFileForDocId(documentId)
        val name = displayName.trim()
        if (name.isEmpty() || name.contains('/') || name.contains('\u0000')) {
            throw FileNotFoundException("文件名无效")
        }
        val target = File(file.parentFile, name)
        if (target.exists()) throw FileNotFoundException("同名文件已存在")
        if (!file.renameTo(target)) throw FileNotFoundException("重命名失败")
        return getDocIdForFile(target)
    }

    override fun querySearchDocuments(
        rootId: String,
        query: String,
        projection: Array<out String>?,
    ): Cursor {
        val cursor = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return cursor
        homeDir.walkTopDown()
            .onEnter { it == homeDir || isInsideHome(it) }
            .take(2000)
            .filter { it != homeDir && it.name.lowercase().contains(needle) }
            .forEach { addDocumentRow(cursor, it) }
        return cursor
    }

    override fun queryRecentDocuments(
        rootId: String,
        projection: Array<out String>?,
    ): Cursor = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean {
        return runCatching {
            val parent = getFileForDocId(parentDocumentId).canonicalFile
            val child = getFileForDocId(documentId).canonicalFile
            child.path == parent.path ||
                child.path.startsWith(parent.path + File.separator)
        }.getOrDefault(false)
    }

    override fun getDocumentType(documentId: String): String =
        getMimeType(getFileForDocId(documentId))

    private fun addDocumentRow(cursor: MatrixCursor, file: File) {
        val documentId = getDocIdForFile(file)
        val isRoot = documentId == ROOT_ID
        val isDir = file.isDirectory
        val row = cursor.newRow()
        if (cursor.columnNames.contains(Document.COLUMN_DOCUMENT_ID)) {
            row.add(Document.COLUMN_DOCUMENT_ID, documentId)
        }
        if (cursor.columnNames.contains(Document.COLUMN_DISPLAY_NAME)) {
            row.add(Document.COLUMN_DISPLAY_NAME, if (isRoot) "CCM" else file.name)
        }
        if (cursor.columnNames.contains(Document.COLUMN_MIME_TYPE)) {
            row.add(Document.COLUMN_MIME_TYPE, getMimeType(file))
        }
        if (cursor.columnNames.contains(Document.COLUMN_SIZE)) {
            row.add(Document.COLUMN_SIZE, if (isDir) 0L else file.length())
        }
        if (cursor.columnNames.contains(Document.COLUMN_LAST_MODIFIED)) {
            row.add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
        }
        if (cursor.columnNames.contains(Document.COLUMN_FLAGS)) {
            var flags = 0
            if (isDir && !isRoot) flags = flags or Document.FLAG_DIR_SUPPORTS_CREATE
            if (isDir) flags = flags or Document.FLAG_DIR_PREFERS_GRID
            if (file.canWrite()) {
                flags = flags or Document.FLAG_SUPPORTS_WRITE
                if (!isRoot) {
                    flags = flags or Document.FLAG_SUPPORTS_DELETE or
                        Document.FLAG_SUPPORTS_RENAME
                }
            }
            row.add(Document.COLUMN_FLAGS, flags)
        }
    }

    private fun getDocIdForFile(file: File): String {
        val canonical = file.canonicalFile
        val home = homeDir.canonicalFile
        return if (canonical.path == home.path) ROOT_ID else canonical.path
    }

    private fun isInsideHome(file: File): Boolean = runCatching {
        val home = homeDir.canonicalFile
        val canonical = file.canonicalFile
        canonical.path == home.path ||
            canonical.path.startsWith(home.path + File.separator)
    }.getOrDefault(false)

    private fun getFileForDocId(documentId: String): File {
        val file = if (documentId == ROOT_ID) homeDir else File(documentId)
        val canonical = runCatching { file.canonicalFile }
            .getOrElse { throw FileNotFoundException("无法解析路径") }
        val home = homeDir.canonicalFile
        val inside = canonical.path == home.path ||
            canonical.path.startsWith(home.path + File.separator)
        if (!inside) throw FileNotFoundException("不在 CCM 主目录内")
        return canonical
    }

    private fun getMimeType(file: File): String {
        if (file.isDirectory) return Document.MIME_TYPE_DIR
        val extension = file.extension.lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?: "application/octet-stream"
    }

    private fun modeToBits(mode: String): Int = when (mode) {
        "r" -> ParcelFileDescriptor.MODE_READ_ONLY
        "w", "wt" -> ParcelFileDescriptor.MODE_WRITE_ONLY or
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
        "wa" -> ParcelFileDescriptor.MODE_WRITE_ONLY or
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_APPEND
        "rw" -> ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE
        "rwt" -> ParcelFileDescriptor.MODE_READ_WRITE or
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
        else -> throw FileNotFoundException("不支持的模式：$mode")
    }

    private fun include(projection: Array<out String>?, column: String): Boolean =
        projection == null || projection.contains(column)
}