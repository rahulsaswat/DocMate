package com.example.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import com.example.image.ImageProcessor
import com.example.storage.FileMetadata
import com.example.storage.FileSizeFormatter
import com.example.storage.SafStorageHelper
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.multipdf.Splitter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.util.Matrix as PdfBoxMatrix
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.util.IdentityHashMap
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PdfProcessor(
  context: Context,
  private val safStorageHelper: SafStorageHelper,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val appContext: Context = context.applicationContext

  suspend fun loadImageSelectionItem(uri: Uri): Result<SelectedImageItem> =
    runSafely {
      withContext(ioDispatcher) {
        val metadata = safStorageHelper.readFileMetadata(uri).getOrThrow()
        val (width, height) = readOrientedImageDimensions(uri)
        val thumb = decodeBoundedImageBitmap(uri, maxDimension = THUMBNAIL_MAX_DIMENSION)
        SelectedImageItem(
          id = "${uri}_${UUID.randomUUID()}",
          metadata = metadata,
          width = width,
          height = height,
          thumbnail = thumb,
        )
      }
    }

  suspend fun loadPdfSourceInfo(uri: Uri): Result<PdfSourceInfo> =
    runSafely {
      withContext(ioDispatcher) {
        ensurePdfBoxInitialized(appContext)
        val metadata = safStorageHelper.readFileMetadata(uri).getOrThrow()
        val tempPdf = copyUriToTempPdf(uri, "inspect_pdf")
        try {
          val pageCount =
            PDDocument.load(tempPdf, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
              if (doc.isEncrypted) {
                throw EncryptedPdfException()
              }
              doc.numberOfPages
            }
          if (pageCount <= 0) {
            throw IOException("Selected PDF contains no pages.")
          }
          PdfSourceInfo(metadata = metadata, pageCount = pageCount)
        } finally {
          tempPdf.delete()
        }
      }
    }

  suspend fun imagesToPdf(
    imageUris: List<Uri>,
    pageSize: PdfPageSizeOption,
    orientation: PdfOrientationOption,
    firstDisplayName: String?,
  ): Result<ProcessedPdfOutputFile> =
    runSafely {
      require(imageUris.isNotEmpty()) { "Select at least one image." }
      withContext(ioDispatcher) {
        ensurePdfBoxInitialized(appContext)
        val outputFile = safStorageHelper.createUniqueTempFile("images_to_pdf", "pdf").getOrThrow()
        val document = PDDocument()
        try {
          for (uri in imageUris) {
            val decoded = decodeBoundedImageBitmap(uri, maxDimension = IMAGE_TO_PDF_MAX_DIMENSION)
            val opaque = ensureOpaqueForPdf(decoded)
            if (opaque !== decoded && !decoded.isRecycled) {
              decoded.recycle()
            }

            try {
              val pageRect = resolvePageRectangle(opaque.width, opaque.height, pageSize, orientation)
              val page = PDPage(pageRect)
              document.addPage(page)

              val pdImage = JPEGFactory.createFromImage(document, opaque, IMAGE_TO_PDF_JPEG_QUALITY)
              val margin = if (pageSize == PdfPageSizeOption.FIT_IMAGE) 0f else STANDARD_PAGE_MARGIN_PT
              val availWidth = (pageRect.width - 2f * margin).coerceAtLeast(1f)
              val availHeight = (pageRect.height - 2f * margin).coerceAtLeast(1f)
              val scale = min(availWidth / opaque.width.toFloat(), availHeight / opaque.height.toFloat())
              val drawWidth = opaque.width.toFloat() * scale
              val drawHeight = opaque.height.toFloat() * scale
              val drawX = (pageRect.width - drawWidth) / 2f
              val drawY = (pageRect.height - drawHeight) / 2f

              PDPageContentStream(document, page).use { contentStream ->
                contentStream.drawImage(pdImage, drawX, drawY, drawWidth, drawHeight)
              }
            } finally {
              if (!opaque.isRecycled) {
                opaque.recycle()
              }
            }
          }

          document.save(outputFile)
          val pageCount = document.numberOfPages
          val sizeBytes = outputFile.length()
          val outName =
            safStorageHelper.buildSuggestedOutputName(
              sourceDisplayName = firstDisplayName,
              suffix = "pdf",
              outputExtension = "pdf",
            )
          ProcessedPdfOutputFile(
            tempFile = outputFile,
            displayName = outName,
            pageCount = pageCount,
            sizeBytes = sizeBytes,
            formattedSize = FileSizeFormatter.format(sizeBytes),
            mimeType = "application/pdf",
            outputExtension = "pdf",
          )
        } catch (t: Throwable) {
          outputFile.delete()
          throw t
        } finally {
          document.close()
        }
      }
    }

  suspend fun compressPdf(
    sourceUri: Uri,
    sourceDisplayName: String?,
    level: PdfCompressionLevel,
  ): Result<ProcessedPdfOutputFile> =
    runSafely {
      withContext(ioDispatcher) {
        ensurePdfBoxInitialized(appContext)
        val tempInput = copyUriToTempPdf(sourceUri, "compress_in")
        val tempOutput = safStorageHelper.createUniqueTempFile("compressed_pdf", "pdf").getOrThrow()
        var document: PDDocument? = null
        try {
          document = PDDocument.load(tempInput, MemoryUsageSetting.setupTempFileOnly())
          if (document.isEncrypted) {
            throw EncryptedPdfException()
          }

          if (level.stripMetadata) {
            document.documentCatalog.metadata = null
            document.documentInformation = PDDocumentInformation()
          }

          val visitedResources = IdentityHashMap<PDResources, Boolean>()
          val replacedStreams = IdentityHashMap<COSStream, PDImageXObject>()

          val pages = document.pages
          for (index in 0 until pages.count) {
            val page = pages[index]
            page.resources?.let { resources ->
              optimizeResources(
                document = document,
                resources = resources,
                level = level,
                visitedResources = visitedResources,
                replacedStreams = replacedStreams,
              )
            }
          }

          document.save(tempOutput)
          val pageCount = document.numberOfPages
          document.close()
          document = null

          val sizeBytes = tempOutput.length()
          val outName =
            safStorageHelper.buildSuggestedOutputName(
              sourceDisplayName = sourceDisplayName,
              suffix = "compressed",
              outputExtension = "pdf",
            )
          ProcessedPdfOutputFile(
            tempFile = tempOutput,
            displayName = outName,
            pageCount = pageCount,
            sizeBytes = sizeBytes,
            formattedSize = FileSizeFormatter.format(sizeBytes),
            mimeType = "application/pdf",
            outputExtension = "pdf",
          )
        } catch (t: Throwable) {
          document?.close()
          tempOutput.delete()
          throw t
        } finally {
          tempInput.delete()
        }
      }
    }

  suspend fun mergePdfs(
    sourceUris: List<Uri>,
    firstDisplayName: String?,
  ): Result<ProcessedPdfOutputFile> =
    runSafely {
      require(sourceUris.size >= 2) { "Select at least 2 PDF files to merge." }
      withContext(ioDispatcher) {
        ensurePdfBoxInitialized(appContext)
        val tempInputs = mutableListOf<File>()
        val tempOutput = safStorageHelper.createUniqueTempFile("merged_pdf", "pdf").getOrThrow()
        try {
          var totalPages = 0
          for ((index, uri) in sourceUris.withIndex()) {
            val tempIn = copyUriToTempPdf(uri, "merge_in_$index")
            tempInputs.add(tempIn)
            PDDocument.load(tempIn, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
              if (doc.isEncrypted) {
                throw EncryptedPdfException()
              }
              totalPages += doc.numberOfPages
            }
          }

          val merger = PDFMergerUtility()
          tempInputs.forEach { merger.addSource(it) }
          merger.destinationFileName = tempOutput.absolutePath
          merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())

          val sizeBytes = tempOutput.length()
          val outName =
            safStorageHelper.buildSuggestedOutputName(
              sourceDisplayName = firstDisplayName,
              suffix = "merged",
              outputExtension = "pdf",
            )
          ProcessedPdfOutputFile(
            tempFile = tempOutput,
            displayName = outName,
            pageCount = totalPages,
            sizeBytes = sizeBytes,
            formattedSize = FileSizeFormatter.format(sizeBytes),
            mimeType = "application/pdf",
            outputExtension = "pdf",
          )
        } catch (t: Throwable) {
          tempOutput.delete()
          throw t
        } finally {
          tempInputs.forEach { it.delete() }
        }
      }
    }

  suspend fun splitExtractPages(
    sourceUri: Uri,
    oneBasedPages: List<Int>,
    sourceDisplayName: String?,
  ): Result<ProcessedPdfOutputFile> =
    runSafely {
      require(oneBasedPages.isNotEmpty()) { "Select at least one page to extract." }
      withContext(ioDispatcher) {
        ensurePdfBoxInitialized(appContext)
        val tempInput = copyUriToTempPdf(sourceUri, "split_in")
        val tempOutput = safStorageHelper.createUniqueTempFile("split_extracted", "pdf").getOrThrow()
        val outDoc = PDDocument()
        try {
          PDDocument.load(tempInput, MemoryUsageSetting.setupTempFileOnly()).use { srcDoc ->
            if (srcDoc.isEncrypted) {
              throw EncryptedPdfException()
            }
            val totalPages = srcDoc.numberOfPages
            for (pageNum in oneBasedPages) {
              if (pageNum !in 1..totalPages) {
                throw IllegalArgumentException("Page $pageNum is outside 1–$totalPages.")
              }
              outDoc.importPage(srcDoc.getPage(pageNum - 1))
            }
            outDoc.save(tempOutput)
          }

          val sizeBytes = tempOutput.length()
          val outName =
            safStorageHelper.buildSuggestedOutputName(
              sourceDisplayName = sourceDisplayName,
              suffix = "extracted",
              outputExtension = "pdf",
            )
          ProcessedPdfOutputFile(
            tempFile = tempOutput,
            displayName = outName,
            pageCount = oneBasedPages.size,
            sizeBytes = sizeBytes,
            formattedSize = FileSizeFormatter.format(sizeBytes),
            mimeType = "application/pdf",
            outputExtension = "pdf",
          )
        } catch (t: Throwable) {
          tempOutput.delete()
          throw t
        } finally {
          outDoc.close()
          tempInput.delete()
        }
      }
    }

  suspend fun splitIntoSeparateFiles(
    sourceUri: Uri,
    pagesPerFile: Int,
    sourceDisplayName: String?,
  ): Result<List<ProcessedPdfOutputFile>> =
    runSafely {
      require(pagesPerFile >= 1) { "Pages per file must be at least 1." }
      withContext(ioDispatcher) {
        ensurePdfBoxInitialized(appContext)
        val tempInput = copyUriToTempPdf(sourceUri, "split_multi_in")
        val createdFiles = mutableListOf<ProcessedPdfOutputFile>()
        try {
          PDDocument.load(tempInput, MemoryUsageSetting.setupTempFileOnly()).use { srcDoc ->
            if (srcDoc.isEncrypted) {
              throw EncryptedPdfException()
            }
            val splitter = Splitter().apply { setSplitAtPage(pagesPerFile) }
            val splitDocs = splitter.split(srcDoc)
            try {
              for ((index, subDoc) in splitDocs.withIndex()) {
                val partNumber = index + 1
                val tempOut =
                  safStorageHelper.createUniqueTempFile("split_part_$partNumber", "pdf").getOrThrow()
                try {
                  subDoc.save(tempOut)
                  val sizeBytes = tempOut.length()
                  val outName =
                    safStorageHelper.buildSuggestedOutputName(
                      sourceDisplayName = sourceDisplayName,
                      suffix = "part_$partNumber",
                      outputExtension = "pdf",
                    )
                  createdFiles.add(
                    ProcessedPdfOutputFile(
                      tempFile = tempOut,
                      displayName = outName,
                      pageCount = subDoc.numberOfPages,
                      sizeBytes = sizeBytes,
                      formattedSize = FileSizeFormatter.format(sizeBytes),
                      mimeType = "application/pdf",
                      outputExtension = "pdf",
                    ),
                  )
                } catch (t: Throwable) {
                  tempOut.delete()
                  throw t
                }
              }
            } finally {
              splitDocs.forEach { doc ->
                try {
                  doc.close()
                } catch (_: Exception) {
                }
              }
            }
          }
          createdFiles.toList()
        } catch (t: Throwable) {
          createdFiles.forEach { it.tempFile.delete() }
          throw t
        } finally {
          tempInput.delete()
        }
      }
    }

  suspend fun pdfToImages(
    sourceUri: Uri,
    oneBasedPages: List<Int>,
    format: PdfImageExportFormat,
    sourceDisplayName: String?,
  ): Result<List<ProcessedPdfOutputFile>> =
    runSafely {
      require(oneBasedPages.isNotEmpty()) { "Select at least one page to render." }
      withContext(ioDispatcher) {
        val tempPdf = copyUriToTempPdf(sourceUri, "render_src")
        val outputs = mutableListOf<ProcessedPdfOutputFile>()
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null

        try {
          pfd = ParcelFileDescriptor.open(tempPdf, ParcelFileDescriptor.MODE_READ_ONLY)
          renderer = PdfRenderer(pfd)
          val totalPages = renderer.pageCount

          for (pageNum in oneBasedPages) {
            if (pageNum !in 1..totalPages) {
              throw IllegalArgumentException("Page $pageNum is outside 1–$totalPages.")
            }

            val page = renderer.openPage(pageNum - 1)
            var fullBitmap: Bitmap? = null
            try {
              val rawW = page.width.coerceAtLeast(1)
              val rawH = page.height.coerceAtLeast(1)
              val longest = max(rawW, rawH).toFloat()
              val scale = min(PDF_RENDER_SCALE_TARGET, PDF_RENDER_MAX_DIMENSION / longest)
              val outW = (rawW * scale).roundToInt().coerceAtLeast(1)
              val outH = (rawH * scale).roundToInt().coerceAtLeast(1)

              fullBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
              Canvas(fullBitmap).drawColor(Color.WHITE)
              page.render(fullBitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

              val outFile =
                safStorageHelper
                  .createUniqueTempFile("page_$pageNum", format.extension)
                  .getOrThrow()
              try {
                FileOutputStream(outFile).use { fos ->
                  val compressFormat =
                    when (format) {
                      PdfImageExportFormat.PNG -> Bitmap.CompressFormat.PNG
                      PdfImageExportFormat.JPG -> Bitmap.CompressFormat.JPEG
                    }
                  val quality = if (format == PdfImageExportFormat.JPG) 90 else 100
                  if (!fullBitmap.compress(compressFormat, quality, fos)) {
                    throw IOException("Failed to encode rendered page $pageNum.")
                  }
                  fos.flush()
                }
                fullBitmap.recycle()
                fullBitmap = null

                val thumb = decodeBoundedFileBitmap(outFile, THUMBNAIL_MAX_DIMENSION)
                val sizeBytes = outFile.length()
                val outName =
                  safStorageHelper.buildSuggestedOutputName(
                    sourceDisplayName = sourceDisplayName,
                    suffix = "page_$pageNum",
                    outputExtension = format.extension,
                  )

                outputs.add(
                  ProcessedPdfOutputFile(
                    tempFile = outFile,
                    displayName = outName,
                    pageCount = 1,
                    sizeBytes = sizeBytes,
                    formattedSize = FileSizeFormatter.format(sizeBytes),
                    mimeType = format.mimeType,
                    outputExtension = format.extension,
                    previewBitmap = thumb,
                  ),
                )
              } catch (t: Throwable) {
                outFile.delete()
                throw t
              }
            } finally {
              if (fullBitmap != null && !fullBitmap.isRecycled) {
                fullBitmap.recycle()
              }
              page.close()
            }
          }
          outputs.toList()
        } catch (sec: SecurityException) {
          outputs.forEach { it.tempFile.delete() }
          throw EncryptedPdfException()
        } catch (t: Throwable) {
          outputs.forEach { it.tempFile.delete() }
          throw t
        } finally {
          try {
            renderer?.close()
          } catch (_: Exception) {
          }
          try {
            pfd?.close()
          } catch (_: Exception) {
          }
          tempPdf.delete()
        }
      }
    }

  suspend fun renderPdfPagePreview(
    sourceUri: Uri,
    oneBasedPage: Int,
  ): Result<PdfPagePreview> =
    runSafely {
      withContext(ioDispatcher) {
        val tempPdf = copyUriToTempPdf(sourceUri, "sign_preview")
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        try {
          pfd = ParcelFileDescriptor.open(tempPdf, ParcelFileDescriptor.MODE_READ_ONLY)
          renderer = PdfRenderer(pfd)
          val totalPages = renderer.pageCount
          if (oneBasedPage !in 1..totalPages) {
            throw IllegalArgumentException("Page $oneBasedPage is outside 1–$totalPages.")
          }

          val page = renderer.openPage(oneBasedPage - 1)
          try {
            val rawW = page.width.coerceAtLeast(1)
            val rawH = page.height.coerceAtLeast(1)
            val longest = max(rawW, rawH).toFloat()
            val scale = SIGNATURE_PAGE_PREVIEW_MAX_DIMENSION / longest
            val outW = (rawW * scale).roundToInt().coerceAtLeast(1)
            val outH = (rawH * scale).roundToInt().coerceAtLeast(1)

            val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).drawColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

            PdfPagePreview(
              pageNumber = oneBasedPage,
              bitmap = bitmap,
              width = outW,
              height = outH,
            )
          } finally {
            page.close()
          }
        } catch (sec: SecurityException) {
          throw EncryptedPdfException()
        } finally {
          try {
            renderer?.close()
          } catch (_: Exception) {
          }
          try {
            pfd?.close()
          } catch (_: Exception) {
          }
          tempPdf.delete()
        }
      }
    }

  suspend fun loadSignatureBitmap(uri: Uri): Result<Bitmap> =
    runSafely {
      withContext(ioDispatcher) {
        decodeBoundedImageBitmap(uri, maxDimension = SIGNATURE_BITMAP_MAX_DIMENSION)
      }
    }

  suspend fun signPdf(
    sourceUri: Uri,
    sourceDisplayName: String?,
    oneBasedPage: Int,
    signatureBitmap: Bitmap,
    centerXNorm: Float,
    centerYNorm: Float,
    widthFraction: Float,
  ): Result<ProcessedPdfOutputFile> =
    runSafely {
      require(!signatureBitmap.isRecycled && signatureBitmap.width > 0 && signatureBitmap.height > 0) {
        "Signature bitmap is not available."
      }
      withContext(ioDispatcher) {
        ensurePdfBoxInitialized(appContext)
        val tempInput = copyUriToTempPdf(sourceUri, "sign_in")
        val tempOutput = safStorageHelper.createUniqueTempFile("signed_pdf", "pdf").getOrThrow()
        var document: PDDocument? = null
        try {
          document = PDDocument.load(tempInput, MemoryUsageSetting.setupTempFileOnly())
          if (document.isEncrypted) {
            throw EncryptedPdfException()
          }
          val totalPages = document.numberOfPages
          if (oneBasedPage !in 1..totalPages) {
            throw IllegalArgumentException("Page $oneBasedPage is outside 1–$totalPages.")
          }

          val page = document.getPage(oneBasedPage - 1)
          val cropBox = page.cropBox ?: page.mediaBox
          val rotation = ((page.rotation % 360) + 360) % 360
          val visPageW = if (rotation == 90 || rotation == 270) cropBox.height else cropBox.width
          val visPageH = if (rotation == 90 || rotation == 270) cropBox.width else cropBox.height
          val pageAspect = visPageW.coerceAtLeast(1f) / visPageH.coerceAtLeast(1f)
          val sigAspect =
            signatureBitmap.width.toFloat().coerceAtLeast(1f) /
              signatureBitmap.height.toFloat().coerceAtLeast(1f)

          val placementBox =
            PdfSignaturePlacementHelper.computeVisualPlacementBox(
              centerXNorm = centerXNorm,
              centerYNorm = centerYNorm,
              widthFraction = widthFraction,
              signatureAspectRatio = sigAspect,
              pageAspectRatio = pageAspect,
            )
          val coeff =
            PdfSignaturePlacementHelper.computePdfDrawMatrixCoefficients(
              cropLowerLeftX = cropBox.lowerLeftX,
              cropLowerLeftY = cropBox.lowerLeftY,
              cropWidthPt = cropBox.width,
              cropHeightPt = cropBox.height,
              pageRotationDegrees = rotation,
              box = placementBox,
            )

          val pdImage = LosslessFactory.createFromImage(document, signatureBitmap)
          PDPageContentStream(
            document,
            page,
            PDPageContentStream.AppendMode.APPEND,
            true,
            true,
          ).use { contentStream ->
            contentStream.saveGraphicsState()
            contentStream.transform(
              PdfBoxMatrix(coeff.a, coeff.b, coeff.c, coeff.d, coeff.tx, coeff.ty),
            )
            contentStream.drawImage(pdImage, 0f, 0f, 1f, 1f)
            contentStream.restoreGraphicsState()
          }

          document.save(tempOutput)
          val pageCount = document.numberOfPages
          document.close()
          document = null

          val sizeBytes = tempOutput.length()
          val outName =
            safStorageHelper.buildSuggestedOutputName(
              sourceDisplayName = sourceDisplayName,
              suffix = "signed",
              outputExtension = "pdf",
            )
          ProcessedPdfOutputFile(
            tempFile = tempOutput,
            displayName = outName,
            pageCount = pageCount,
            sizeBytes = sizeBytes,
            formattedSize = FileSizeFormatter.format(sizeBytes),
            mimeType = "application/pdf",
            outputExtension = "pdf",
          )
        } catch (t: Throwable) {
          document?.close()
          tempOutput.delete()
          throw t
        } finally {
          tempInput.delete()
        }
      }
    }

  suspend fun saveSingleToDestination(
    outputFile: ProcessedPdfOutputFile,
    sourceUris: Collection<Uri>,
    destinationUri: Uri,
  ): Result<FileMetadata> {
    if (!outputFile.tempFile.exists() || outputFile.tempFile.length() <= 0L) {
      return Result.failure(
        FileNotFoundException("Generated output is no longer available. Please run the tool again."),
      )
    }
    return safStorageHelper.writeToNewDocument(
      targetUri = destinationUri,
      sourceUris = sourceUris,
    ) { outputStream ->
      FileInputStream(outputFile.tempFile).use { inputStream ->
        val buffer = ByteArray(IO_BUFFER_SIZE)
        while (true) {
          val read = inputStream.read(buffer)
          if (read < 0) break
          outputStream.write(buffer, 0, read)
        }
      }
    }
  }

  suspend fun saveMultipleToTreeUri(
    treeUri: Uri,
    outputs: List<ProcessedPdfOutputFile>,
    sourceUris: Collection<Uri>,
  ): Result<Int> =
    saveMultipleToTreeUriDetailed(treeUri, outputs, sourceUris).map { it.size }

  suspend fun saveMultipleToTreeUriDetailed(
    treeUri: Uri,
    outputs: List<ProcessedPdfOutputFile>,
    sourceUris: Collection<Uri>,
  ): Result<List<Pair<ProcessedPdfOutputFile, FileMetadata>>> =
    runSafely {
      withContext(ioDispatcher) {
        val resolver = appContext.contentResolver
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val savedItems = mutableListOf<Pair<ProcessedPdfOutputFile, FileMetadata>>()

        for (item in outputs) {
          if (!item.tempFile.exists() || item.tempFile.length() <= 0L) {
            throw FileNotFoundException("Generated file ${item.displayName} is no longer available.")
          }
          val targetDocUri =
            DocumentsContract.createDocument(
              resolver,
              parentDocUri,
              item.mimeType,
              item.displayName,
            ) ?: throw IOException("Unable to create ${item.displayName} in selected folder.")

          val savedMeta =
            safStorageHelper
              .writeToNewDocument(targetUri = targetDocUri, sourceUris = sourceUris) { outputStream ->
                FileInputStream(item.tempFile).use { inputStream ->
                  val buffer = ByteArray(IO_BUFFER_SIZE)
                  while (true) {
                    val read = inputStream.read(buffer)
                    if (read < 0) break
                    outputStream.write(buffer, 0, read)
                  }
                }
              }
              .getOrThrow()
          savedItems.add(item to savedMeta)
        }
        savedItems.toList()
      }
    }

  fun getShareContentUri(file: File): Uri? {
    if (!file.exists() || file.length() <= 0L) return null
    return try {
      FileProvider.getUriForFile(
        appContext,
        "${appContext.packageName}.fileprovider",
        file,
      )
    } catch (_: Exception) {
      null
    }
  }

  private fun optimizeResources(
    document: PDDocument,
    resources: PDResources,
    level: PdfCompressionLevel,
    visitedResources: IdentityHashMap<PDResources, Boolean>,
    replacedStreams: IdentityHashMap<COSStream, PDImageXObject>,
  ) {
    if (visitedResources.containsKey(resources)) return
    visitedResources[resources] = true

    val names = resources.xObjectNames?.toList().orEmpty()
    for (name in names) {
      val xObject =
        try {
          resources.getXObject(name)
        } catch (_: Exception) {
          continue
        }

      when (xObject) {
        is PDImageXObject -> {
          val cosStream = xObject.cosObject
          val cachedReplacement = replacedStreams[cosStream]
          if (cachedReplacement != null) {
            resources.put(name, cachedReplacement)
            continue
          }

          if (xObject.isStencil || xObject.softMask != null) {
            continue
          }

          val originalStreamLen = cosStream.length
          if (originalStreamLen in 1L..MIN_COMPRESSIBLE_IMAGE_BYTES) {
            continue
          }

          val replacement =
            tryCompressImageXObject(
              document = document,
              imageXObject = xObject,
              originalStreamLength = originalStreamLen,
              level = level,
            )
          if (replacement != null) {
            replacedStreams[cosStream] = replacement
            resources.put(name, replacement)
          }
        }
        is PDFormXObject -> {
          xObject.resources?.let { nested ->
            optimizeResources(
              document = document,
              resources = nested,
              level = level,
              visitedResources = visitedResources,
              replacedStreams = replacedStreams,
            )
          }
        }
      }
    }
  }

  private fun tryCompressImageXObject(
    document: PDDocument,
    imageXObject: PDImageXObject,
    originalStreamLength: Long,
    level: PdfCompressionLevel,
  ): PDImageXObject? {
    var extracted: Bitmap? = null
    var scaled: Bitmap? = null
    var opaque: Bitmap? = null
    return try {
      extracted = imageXObject.image ?: return null
      val longest = max(extracted.width, extracted.height)
      val working =
        if (longest > level.maxImageDimension) {
          val scale = level.maxImageDimension.toFloat() / longest.toFloat()
          val newW = (extracted.width * scale).roundToInt().coerceAtLeast(1)
          val newH = (extracted.height * scale).roundToInt().coerceAtLeast(1)
          Bitmap.createScaledBitmap(extracted, newW, newH, true).also {
            scaled = it
          }
        } else {
          extracted
        }

      opaque = ensureOpaqueForPdf(working)

      val baos = ByteArrayOutputStream()
      if (!opaque.compress(Bitmap.CompressFormat.JPEG, level.jpegQualityPercent, baos)) {
        return null
      }
      val encodedBytes = baos.toByteArray()
      val shouldReplace =
        encodedBytes.isNotEmpty() &&
          (originalStreamLength <= 0L || encodedBytes.size.toLong() < originalStreamLength)

      if (!shouldReplace) {
        null
      } else {
        ByteArrayInputStream(encodedBytes).use { input ->
          JPEGFactory.createFromStream(document, input)
        }
      }
    } catch (_: OutOfMemoryError) {
      null
    } catch (_: Exception) {
      null
    } finally {
      if (opaque != null && opaque !== scaled && opaque !== extracted && !opaque.isRecycled) {
        opaque.recycle()
      }
      if (scaled != null && scaled !== extracted && !scaled.isRecycled) {
        scaled.recycle()
      }
      if (extracted != null && !extracted.isRecycled) {
        extracted.recycle()
      }
    }
  }

  private suspend fun copyUriToTempPdf(uri: Uri, prefix: String): File {
    val tempFile = safStorageHelper.createUniqueTempFile(prefix, "pdf").getOrThrow()
    return try {
      safStorageHelper
        .withInputStream(uri) { input ->
          FileOutputStream(tempFile).use { output ->
            val buffer = ByteArray(IO_BUFFER_SIZE)
            while (true) {
              val read = input.read(buffer)
              if (read < 0) break
              output.write(buffer, 0, read)
            }
            output.flush()
          }
        }
        .getOrThrow()
      tempFile
    } catch (t: Throwable) {
      tempFile.delete()
      throw t
    }
  }

  private fun resolvePageRectangle(
    imageWidth: Int,
    imageHeight: Int,
    pageSize: PdfPageSizeOption,
    orientation: PdfOrientationOption,
  ): PDRectangle =
    when (pageSize) {
      PdfPageSizeOption.A4 -> orientRect(PDRectangle.A4, orientation)
      PdfPageSizeOption.LETTER -> orientRect(PDRectangle.LETTER, orientation)
      PdfPageSizeOption.FIT_IMAGE -> {
        val (fitW, fitH) = PdfPageRangeParser.computeFitPagePoints(imageWidth, imageHeight)
        PDRectangle(fitW, fitH)
      }
    }

  private fun orientRect(base: PDRectangle, orientation: PdfOrientationOption): PDRectangle =
    when (orientation) {
      PdfOrientationOption.PORTRAIT ->
        PDRectangle(min(base.width, base.height), max(base.width, base.height))
      PdfOrientationOption.LANDSCAPE ->
        PDRectangle(max(base.width, base.height), min(base.width, base.height))
    }

  private suspend fun readOrientedImageDimensions(uri: Uri): Pair<Int, Int> {
    val orientation = readExifOrientation(uri)
    val options =
      safStorageHelper
        .withInputStream(uri) { stream ->
          BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            BitmapFactory.decodeStream(stream, null, this)
          }
        }
        .getOrThrow()

    if (options.outWidth <= 0 || options.outHeight <= 0) {
      throw IOException("Selected file is not a valid image.")
    }

    val swapAxes =
      orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
        orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
        orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
        orientation == ExifInterface.ORIENTATION_TRANSVERSE

    return if (swapAxes) options.outHeight to options.outWidth else options.outWidth to options.outHeight
  }

  private suspend fun decodeBoundedImageBitmap(uri: Uri, maxDimension: Int): Bitmap {
    val rawOptions =
      safStorageHelper
        .withInputStream(uri) { stream ->
          BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            BitmapFactory.decodeStream(stream, null, this)
          }
        }
        .getOrThrow()

    if (rawOptions.outWidth <= 0 || rawOptions.outHeight <= 0) {
      throw IOException("Unable to read image dimensions.")
    }

    val orientation = readExifOrientation(uri)
    var sampleSize =
      ImageProcessor.calculateInSampleSize(rawOptions.outWidth, rawOptions.outHeight, maxDimension)

    for (attempt in 0..3) {
      try {
        val decoded =
          safStorageHelper
            .withInputStream(uri) { stream ->
              val decodeOpts =
                BitmapFactory.Options().apply {
                  inSampleSize = sampleSize
                  inPreferredConfig =
                    if (attempt >= 2) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
                }
              BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
            .getOrThrow()
            ?: throw IOException("Unable to decode selected image.")

        return applyExifOrientation(decoded, orientation)
      } catch (_: OutOfMemoryError) {
        sampleSize *= 2
      }
    }
    throw IOException("Image is too large to embed safely in memory.")
  }

  private suspend fun readExifOrientation(uri: Uri): Int =
    safStorageHelper
      .withInputStream(uri) { stream ->
        try {
          ExifInterface(stream).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
          )
        } catch (_: Exception) {
          ExifInterface.ORIENTATION_NORMAL
        }
      }
      .getOrDefault(ExifInterface.ORIENTATION_NORMAL)

  private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
      ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
      ExifInterface.ORIENTATION_TRANSPOSE -> {
        matrix.postRotate(90f)
        matrix.preScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_TRANSVERSE -> {
        matrix.postRotate(270f)
        matrix.preScale(-1f, 1f)
      }
      else -> return bitmap
    }

    val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (rotated !== bitmap) {
      bitmap.recycle()
    }
    return rotated
  }

  private fun decodeBoundedFileBitmap(file: File, maxDimension: Int): Bitmap? {
    val bounds =
      BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        BitmapFactory.decodeFile(file.absolutePath, this)
      }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val sampleSize =
      ImageProcessor.calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
    return BitmapFactory.Options().run {
      inSampleSize = sampleSize
      inPreferredConfig = Bitmap.Config.ARGB_8888
      BitmapFactory.decodeFile(file.absolutePath, this)
    }
  }

  private fun ensureOpaqueForPdf(bitmap: Bitmap): Bitmap {
    if (!bitmap.hasAlpha()) return bitmap
    val opaque = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(opaque)
    canvas.drawColor(Color.WHITE)
    canvas.drawBitmap(bitmap, 0f, 0f, null)
    return opaque
  }

  private inline fun <T> runSafely(block: () -> T): Result<T> =
    try {
      Result.success(block())
    } catch (cancel: CancellationException) {
      throw cancel
    } catch (t: Throwable) {
      Result.failure(t)
    }

  class EncryptedPdfException :
    IllegalStateException("Encrypted or password-protected PDFs cannot be processed.")

  companion object {
    private const val IMAGE_TO_PDF_MAX_DIMENSION = 2200
    private const val IMAGE_TO_PDF_JPEG_QUALITY = 0.88f
    private const val STANDARD_PAGE_MARGIN_PT = 24f
    private const val THUMBNAIL_MAX_DIMENSION = 320
    private const val MIN_COMPRESSIBLE_IMAGE_BYTES = 4096L
    private const val PDF_RENDER_SCALE_TARGET = 2.0f
    private const val PDF_RENDER_MAX_DIMENSION = 2048f
    private const val SIGNATURE_PAGE_PREVIEW_MAX_DIMENSION = 1280f
    private const val SIGNATURE_BITMAP_MAX_DIMENSION = 1024
    private const val IO_BUFFER_SIZE = 8 * 1024

    private val initLock = Any()

    @Volatile private var pdfBoxInitialized = false

    fun ensurePdfBoxInitialized(context: Context) {
      if (!pdfBoxInitialized) {
        synchronized(initLock) {
          if (!pdfBoxInitialized) {
            PDFBoxResourceLoader.init(context.applicationContext)
            pdfBoxInitialized = true
          }
        }
      }
    }

    fun renderStrokesToBitmap(
      strokes: List<SignatureStroke>,
      padAspectRatio: Float = 2.2f,
    ): Bitmap? {
      if (strokes.isEmpty()) return null
      val canvasW = 1000
      val canvasH = (canvasW / padAspectRatio.coerceIn(1f, 4f)).roundToInt().coerceAtLeast(240)
      val fullBitmap = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(fullBitmap)
      val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeCap = Paint.Cap.ROUND
          strokeJoin = Paint.Join.ROUND
        }

      var minX = canvasW.toFloat()
      var minY = canvasH.toFloat()
      var maxX = 0f
      var maxY = 0f
      var maxHalfStroke = 6f
      var hasPoint = false

      strokes.forEach { stroke ->
        val points = stroke.points
        if (points.isEmpty()) return@forEach
        val strokePx = (stroke.strokeWidthFraction * canvasH).coerceIn(4f, 28f)
        maxHalfStroke = max(maxHalfStroke, strokePx / 2f)
        paint.color = stroke.colorArgb
        paint.strokeWidth = strokePx

        if (points.size == 1) {
          val px = points.first().xNorm.coerceIn(0f, 1f) * canvasW
          val py = points.first().yNorm.coerceIn(0f, 1f) * canvasH
          paint.style = Paint.Style.FILL
          canvas.drawCircle(px, py, strokePx / 2f, paint)
          paint.style = Paint.Style.STROKE
          minX = min(minX, px)
          minY = min(minY, py)
          maxX = max(maxX, px)
          maxY = max(maxY, py)
          hasPoint = true
        } else {
          val path = Path()
          points.forEachIndexed { index, pt ->
            val px = pt.xNorm.coerceIn(0f, 1f) * canvasW
            val py = pt.yNorm.coerceIn(0f, 1f) * canvasH
            if (index == 0) {
              path.moveTo(px, py)
            } else {
              val prev = points[index - 1]
              val prevX = prev.xNorm.coerceIn(0f, 1f) * canvasW
              val prevY = prev.yNorm.coerceIn(0f, 1f) * canvasH
              path.quadTo(prevX, prevY, (prevX + px) / 2f, (prevY + py) / 2f)
            }
            minX = min(minX, px)
            minY = min(minY, py)
            maxX = max(maxX, px)
            maxY = max(maxY, py)
            hasPoint = true
          }
          val last = points.last()
          path.lineTo(last.xNorm.coerceIn(0f, 1f) * canvasW, last.yNorm.coerceIn(0f, 1f) * canvasH)
          canvas.drawPath(path, paint)
        }
      }

      if (!hasPoint) {
        fullBitmap.recycle()
        return null
      }

      val pad = maxHalfStroke + 14f
      val cropLeft = (minX - pad).roundToInt().coerceIn(0, canvasW - 1)
      val cropTop = (minY - pad).roundToInt().coerceIn(0, canvasH - 1)
      val cropRight = (maxX + pad).roundToInt().coerceIn(cropLeft + 1, canvasW)
      val cropBottom = (maxY + pad).roundToInt().coerceIn(cropTop + 1, canvasH)
      val cropW = (cropRight - cropLeft).coerceAtLeast(24).coerceAtMost(canvasW - cropLeft)
      val cropH = (cropBottom - cropTop).coerceAtLeast(24).coerceAtMost(canvasH - cropTop)

      val cropped = Bitmap.createBitmap(fullBitmap, cropLeft, cropTop, cropW, cropH)
      if (cropped !== fullBitmap) {
        fullBitmap.recycle()
      }
      return cropped
    }
  }
}
