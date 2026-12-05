package com.readawake.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.readawake.app.R
import com.readawake.app.pdf.PdfDocumentController
import com.readawake.app.pdf.PdfOpenResult
import com.readawake.app.pdf.PdfReadingProgressStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface PdfReaderDocumentState {
    data object Idle : PdfReaderDocumentState
    data object Loading : PdfReaderDocumentState

    data class Ready(
        val documentUri: String,
        val title: String,
        val pageCount: Int,
        val defaultAspectRatio: Float,
        val initialPageIndex: Int
    ) : PdfReaderDocumentState

    data class Error(@param:StringRes val messageRes: Int) : PdfReaderDocumentState
}

class PdfReaderViewModel(application: Application) : AndroidViewModel(application) {

    private val documentController = PdfDocumentController(application)
    private val progressStore = PdfReadingProgressStore(application)

    private val _documentState = MutableStateFlow<PdfReaderDocumentState>(PdfReaderDocumentState.Idle)
    val documentState: StateFlow<PdfReaderDocumentState> = _documentState.asStateFlow()

    private val _nightModeEnabled = MutableStateFlow(progressStore.isNightReadingModeEnabled())
    val nightModeEnabled: StateFlow<Boolean> = _nightModeEnabled.asStateFlow()

    private var openJob: Job? = null
    private var prefetchJob: Job? = null
    private var openedUri: Uri? = null

    fun openPdf(uri: Uri) {
        if (openedUri == uri && _documentState.value is PdfReaderDocumentState.Ready) {
            return
        }
        openedUri = uri
        openJob?.cancel()
        prefetchJob?.cancel()
        _documentState.value = PdfReaderDocumentState.Loading

        openJob = viewModelScope.launch {
            when (val result = documentController.open(uri)) {
                is PdfOpenResult.Success -> {
                    val savedPage = progressStore.getLastPage(
                        documentUri = uri.toString(),
                        pageCount = result.pageCount
                    )
                    _documentState.value = PdfReaderDocumentState.Ready(
                        documentUri = uri.toString(),
                        title = result.title,
                        pageCount = result.pageCount,
                        defaultAspectRatio = result.defaultAspectRatio,
                        initialPageIndex = savedPage
                    )
                }
                PdfOpenResult.PasswordProtected -> {
                    _documentState.value = PdfReaderDocumentState.Error(
                        R.string.pdf_error_password_protected
                    )
                }
                PdfOpenResult.CorruptedOrUnsupported -> {
                    _documentState.value = PdfReaderDocumentState.Error(
                        R.string.pdf_error_corrupted
                    )
                }
                PdfOpenResult.FileNotAccessible -> {
                    _documentState.value = PdfReaderDocumentState.Error(
                        R.string.pdf_error_inaccessible
                    )
                }
            }
        }
    }

    fun closePdf() {
        openJob?.cancel()
        prefetchJob?.cancel()
        openedUri = null
        documentController.closeAsync()
        _documentState.value = PdfReaderDocumentState.Idle
    }

    fun onPageSettled(
        documentUri: String,
        pageIndex: Int,
        pageCount: Int,
        targetWidthPx: Int
    ) {
        progressStore.saveLastPage(
            documentUri = documentUri,
            pageIndex = pageIndex,
            pageCount = pageCount
        )
        prefetchAdjacentPages(
            currentPage = pageIndex,
            pageCount = pageCount,
            targetWidthPx = targetWidthPx
        )
    }

    fun toggleNightMode() {
        val next = !_nightModeEnabled.value
        _nightModeEnabled.value = next
        progressStore.setNightReadingModeEnabled(next)
    }

    fun getCachedBitmap(pageIndex: Int): Bitmap? =
        documentController.getCachedBitmap(pageIndex)

    fun getCachedAspectRatio(pageIndex: Int): Float? =
        documentController.getCachedAspectRatio(pageIndex)

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Pair<Bitmap, Float>? =
        documentController.renderPage(pageIndex, targetWidthPx)

    private fun prefetchAdjacentPages(
        currentPage: Int,
        pageCount: Int,
        targetWidthPx: Int
    ) {
        if (pageCount <= 1 || targetWidthPx <= 0) return
        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch(Dispatchers.IO) {
            val candidates = buildList {
                if (currentPage in 0 until pageCount) add(currentPage)
                if (currentPage + 1 < pageCount) add(currentPage + 1)
                if (currentPage - 1 >= 0) add(currentPage - 1)
            }
            for (index in candidates) {
                ensureActive()
                if (documentController.getCachedBitmap(index) == null) {
                    documentController.renderPage(index, targetWidthPx)
                }
            }
        }
    }

    override fun onCleared() {
        openJob?.cancel()
        prefetchJob?.cancel()
        documentController.closeAsync()
        super.onCleared()
    }
}
