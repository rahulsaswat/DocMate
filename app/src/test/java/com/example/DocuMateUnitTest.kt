package com.example

import com.example.domain.model.DocuToolsCatalog
import com.example.domain.model.ToolCategory
import com.example.domain.model.ToolId
import com.example.history.HistoryEntry
import com.example.history.HistoryJsonCodec
import com.example.history.HistoryStatus
import com.example.history.HistoryStoreHelper
import com.example.image.CropAspectRatio
import com.example.image.ImageOutputFormat
import com.example.image.ImageProcessor
import com.example.image.NormalizedCropRect
import com.example.image.PassportPresets
import com.example.image.ResizePresets
import com.example.image.SizeUnit
import com.example.pdf.PdfCompressionLevel
import com.example.pdf.PdfPageRangeParser
import com.example.pdf.PdfSignaturePlacementHelper
import com.example.settings.AppLanguage
import com.example.settings.AppThemeMode
import com.example.settings.LocaleHelper.toLocale
import com.example.storage.FileSizeFormatter
import com.example.storage.SafStorageHelper
import com.example.ui.navigation.DocuMateRoutes
import com.example.ui.navigation.TopLevelDestination
import com.example.ui.screens.HistoryUiState
import com.example.ui.screens.ToolFilterHelper
import com.example.ui.screens.ToolFilterOption
import com.example.ui.workspace.CompressImageUiState
import com.example.ui.workspace.CompressPdfUiState
import com.example.ui.workspace.ConvertFormatUiState
import com.example.ui.workspace.CropImageUiState
import com.example.ui.workspace.ImageToPdfUiState
import com.example.ui.workspace.MergePdfUiState
import com.example.ui.workspace.PassportPhotoUiState
import com.example.ui.workspace.PdfToImageUiState
import com.example.ui.workspace.ResizeImageUiState
import com.example.ui.workspace.SignPdfUiState
import com.example.ui.workspace.SplitPdfUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocuMateUnitTest {

  @Test
  fun `catalog exposes strictly the 11 core tools including sign on pdf`() {
    assertEquals(11, DocuToolsCatalog.allTools.size)
    assertEquals(6, DocuToolsCatalog.pdfTools.size)
    assertEquals(5, DocuToolsCatalog.imageTools.size)
    assertEquals(11, DocuToolsCatalog.allTools.map { it.id }.toSet().size)
    assertTrue(DocuToolsCatalog.pdfTools.all { it.category == ToolCategory.PDF })
    assertTrue(DocuToolsCatalog.imageTools.all { it.category == ToolCategory.IMAGE })
    assertEquals("Image to PDF", DocuToolsCatalog.findById(ToolId.IMAGE_TO_PDF).title)
    assertEquals("Sign on PDF", DocuToolsCatalog.findById(ToolId.SIGN_ON_PDF).title)
    assertEquals(ToolCategory.PDF, DocuToolsCatalog.findById(ToolId.SIGN_ON_PDF).category)
    assertEquals(
      "Passport Photo & Signature",
      DocuToolsCatalog.findById(ToolId.PASSPORT_PHOTO_SIGNATURE).title,
    )
    assertTrue(DocuToolsCatalog.allTools.none { it.title.contains("Word", ignoreCase = true) })
  }

  @Test
  fun `tool filter helper filters by category and case insensitive query`() {
    assertEquals(11, ToolFilterHelper.filter(filterOption = ToolFilterOption.ALL).size)
    assertEquals(6, ToolFilterHelper.filter(filterOption = ToolFilterOption.PDF).size)
    assertEquals(5, ToolFilterHelper.filter(filterOption = ToolFilterOption.IMAGE).size)

    val compressMatches = ToolFilterHelper.filter(query = "  compress ", filterOption = ToolFilterOption.ALL)
    assertEquals(listOf(ToolId.COMPRESS_PDF, ToolId.COMPRESS_IMAGE), compressMatches.map { it.id })

    val pdfOnlyCompress = ToolFilterHelper.filter(query = "compress", filterOption = ToolFilterOption.PDF)
    assertEquals(listOf(ToolId.COMPRESS_PDF), pdfOnlyCompress.map { it.id })

    val signMatches = ToolFilterHelper.filter(query = "sign", filterOption = ToolFilterOption.PDF)
    assertEquals(listOf(ToolId.SIGN_ON_PDF), signMatches.map { it.id })

    val passportMatches = ToolFilterHelper.filter(query = "passport", filterOption = ToolFilterOption.IMAGE)
    assertEquals(listOf(ToolId.PASSPORT_PHOTO_SIGNATURE), passportMatches.map { it.id })

    assertTrue(ToolFilterHelper.filter(query = "nonexistent", filterOption = ToolFilterOption.ALL).isEmpty())
  }

  @Test
  fun `navigation defines exactly four top level tabs and valid tool workspace routes`() {
    assertEquals(
      listOf(
        DocuMateRoutes.ROUTE_HOME,
        DocuMateRoutes.ROUTE_TOOLS,
        DocuMateRoutes.ROUTE_HISTORY,
        DocuMateRoutes.ROUTE_SETTINGS,
      ),
      TopLevelDestination.entries.map { it.route },
    )

    ToolId.entries.forEach { toolId ->
      val route = DocuMateRoutes.toolWorkspace(toolId)
      assertEquals("workspace/${toolId.name}", route)
      assertEquals(toolId, DocuMateRoutes.parseToolId(toolId.name))
    }

    assertNull(DocuMateRoutes.parseToolId(null))
    assertNull(DocuMateRoutes.parseToolId("UNKNOWN_TOOL"))
  }

  @Test
  fun `image processor calculates safe sample sizes, aspect ratios, and target bytes`() {
    assertEquals(1, ImageProcessor.calculateInSampleSize(800, 600, 1024))
    assertEquals(2, ImageProcessor.calculateInSampleSize(4000, 3000, 1024))
    assertEquals(4, ImageProcessor.calculateInSampleSize(8000, 6000, 1024))

    assertEquals(540, ImageProcessor.calculateAspectHeight(960, 1920, 1080))
    assertEquals(1920, ImageProcessor.calculateAspectWidth(1080, 1920, 1080))

    assertEquals(204_800L, ImageProcessor.calculateTargetBytes("200", SizeUnit.KB))
    assertEquals(1_572_864L, ImageProcessor.calculateTargetBytes("1.5", SizeUnit.MB))
    assertNull(ImageProcessor.calculateTargetBytes("0", SizeUnit.KB))
    assertNull(ImageProcessor.calculateTargetBytes("-5", SizeUnit.MB))
    assertNull(ImageProcessor.calculateTargetBytes("abc", SizeUnit.KB))

    assertEquals(4, ResizePresets.common.size)
  }

  @Test
  fun `crop mapping, aspect fitting, format detection, and passport presets work cleanly`() {
    val fullCrop =
      ImageProcessor.mapNormalizedCropToPixels(
        cropRect = NormalizedCropRect(0f, 0f, 1f, 1f),
        bitmapWidth = 1000,
        bitmapHeight = 800,
      )
    assertEquals(0, fullCrop.x)
    assertEquals(0, fullCrop.y)
    assertEquals(1000, fullCrop.width)
    assertEquals(800, fullCrop.height)

    val halfCrop =
      ImageProcessor.mapNormalizedCropToPixels(
        cropRect = NormalizedCropRect(0.25f, 0.25f, 0.75f, 0.75f),
        bitmapWidth = 1000,
        bitmapHeight = 800,
      )
    assertEquals(250, halfCrop.x)
    assertEquals(200, halfCrop.y)
    assertEquals(500, halfCrop.width)
    assertEquals(400, halfCrop.height)

    val squareFit = ImageProcessor.fitCenteredAspectCrop(1600, 900, CropAspectRatio.SQUARE.ratio)
    val squarePixels = ImageProcessor.mapNormalizedCropToPixels(squareFit, 1600, 900)
    assertEquals(squarePixels.width, squarePixels.height)

    assertEquals(ImageOutputFormat.PNG, ImageProcessor.detectOutputFormat("image/png", "scan.png"))
    assertEquals(ImageOutputFormat.WEBP, ImageProcessor.detectOutputFormat("image/webp", "pic.webp"))
    assertEquals(ImageOutputFormat.JPG, ImageProcessor.detectOutputFormat("application/octet-stream", "photo.jpeg"))

    assertEquals(5, PassportPresets.common.size)
  }

  @Test
  fun `file size formatter formats bytes KB and MB cleanly`() {
    assertEquals("0 B", FileSizeFormatter.format(0L))
    assertEquals("512 B", FileSizeFormatter.format(512L))
    assertEquals("1.0 KB", FileSizeFormatter.format(1024L))
    assertEquals("1.5 KB", FileSizeFormatter.format(1536L))
    assertEquals("1.00 MB", FileSizeFormatter.format(1024L * 1024L))
    assertEquals("2.50 MB", FileSizeFormatter.format(2621440L))
    assertEquals("Unknown size", FileSizeFormatter.format(null))
    assertEquals("Unknown size", FileSizeFormatter.format(-1L))
  }

  @Test
  fun `suggested output name builds non destructive filename`() {
    assertEquals(
      "report_compressed.pdf",
      SafStorageHelper.formatOutputFileName("report.pdf", "compressed", "pdf"),
    )
    assertEquals(
      "photo_resized.jpg",
      SafStorageHelper.formatOutputFileName("photo.png", "resized", "jpg"),
    )
    assertEquals(
      "documate_output_cropped.png",
      SafStorageHelper.formatOutputFileName(null, "cropped", "png"),
    )
  }

  @Test
  fun `pdf page range parser parses ranges, singles, deduplicates, and rejects invalid inputs`() {
    assertEquals(listOf(1, 2, 3, 5, 7, 8), PdfPageRangeParser.parse("1-3, 5, 7-8, 2", 10).getOrThrow())
    assertEquals(listOf(4), PdfPageRangeParser.parse("4", 4).getOrThrow())

    assertTrue(PdfPageRangeParser.parse("", 5).isFailure)
    assertTrue(PdfPageRangeParser.parse("0-2", 5).isFailure)
    assertTrue(PdfPageRangeParser.parse("3-6", 5).isFailure)
    assertTrue(PdfPageRangeParser.parse("4-2", 5).isFailure)
    assertTrue(PdfPageRangeParser.parse("1,,2", 5).isFailure)
    assertTrue(PdfPageRangeParser.parse("abc", 5).isFailure)
  }

  @Test
  fun `pdf list move helper and fit page points behave deterministically`() {
    val items = listOf("a.pdf", "b.pdf", "c.pdf")
    assertEquals(listOf("b.pdf", "a.pdf", "c.pdf"), PdfPageRangeParser.moveItem(items, 0, 1))
    assertEquals(items, PdfPageRangeParser.moveItem(items, 0, 0))
    assertEquals(items, PdfPageRangeParser.moveItem(items, -1, 1))

    val (w, h) = PdfPageRangeParser.computeFitPagePoints(imageWidthPx = 2000, imageHeightPx = 1000, longestSidePt = 842f)
    assertEquals(842f, w, 0.01f)
    assertEquals(421f, h, 0.01f)

    assertTrue(PdfCompressionLevel.HIGH.jpegQualityPercent < PdfCompressionLevel.MEDIUM.jpegQualityPercent)
    assertTrue(PdfCompressionLevel.MEDIUM.jpegQualityPercent < PdfCompressionLevel.LOW.jpegQualityPercent)
  }

  @Test
  fun `settings preference keys and stale temp cleanup cutoff behave safely`() {
    assertEquals(15, AppLanguage.entries.size)
    AppLanguage.entries.forEach { language ->
      assertEquals(language, AppLanguage.fromKey(language.storageKey))
      assertEquals(language.storageKey, language.toLocale().language)
      assertTrue(language.nativeName.isNotBlank())
      assertTrue(language.englishName.isNotBlank())
    }
    assertEquals(AppLanguage.ENGLISH, AppLanguage.fromKey("en"))
    assertEquals(AppLanguage.HINDI, AppLanguage.fromKey("hi"))
    assertEquals(AppLanguage.ENGLISH, AppLanguage.fromKey(null))
    assertEquals(AppLanguage.ENGLISH, AppLanguage.fromKey("unknown"))

    assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromKey("light"))
    assertEquals(AppThemeMode.DARK, AppThemeMode.fromKey("dark"))
    assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromKey("system"))
    assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromKey(null))

    val cutoff = SafStorageHelper.sessionCutoffMillis()
    assertTrue(SafStorageHelper.shouldDeleteStaleFile(cutoff - 1L, cutoff))
    assertFalse(SafStorageHelper.shouldDeleteStaleFile(cutoff, cutoff))
    assertFalse(SafStorageHelper.shouldDeleteStaleFile(System.currentTimeMillis(), cutoff))
  }

  @Test
  fun `localization resources, locales, localized search, and page range error reasons work cleanly`() {
    assertEquals("en", AppLanguage.ENGLISH.toLocale().language)
    assertEquals("hi", AppLanguage.HINDI.toLocale().language)
    assertEquals("ar", AppLanguage.ARABIC.toLocale().language)
    assertEquals("te", AppLanguage.TELUGU.toLocale().language)

    DocuToolsCatalog.allTools.forEach { tool ->
      assertTrue(tool.titleRes != 0)
      assertTrue(tool.descriptionRes != 0)
    }

    ResizePresets.common.forEach { preset ->
      assertTrue(preset.labelRes != 0)
    }

    PassportPresets.common.forEach { preset ->
      assertTrue(preset.labelRes != 0)
    }

    assertTrue(CropAspectRatio.FREE.labelRes != null && CropAspectRatio.FREE.labelRes != 0)

    val hindiFilterMatches =
      ToolFilterHelper.filter(
        query = "पासपोर्ट",
        filterOption = ToolFilterOption.IMAGE,
        localizedTitleProvider = { tool ->
          if (tool.id == ToolId.PASSPORT_PHOTO_SIGNATURE) "पासपोर्ट फ़ोटो व हस्ताक्षर" else tool.title
        },
      )
    assertEquals(listOf(ToolId.PASSPORT_PHOTO_SIGNATURE), hindiFilterMatches.map { it.id })

    val invertedError = PdfPageRangeParser.parse("5-2", 6).exceptionOrNull()
    assertTrue(invertedError is PdfPageRangeParser.PageRangeValidationException)
    assertEquals(
      PdfPageRangeParser.PageRangeErrorReason.RANGE_INVERTED,
      (invertedError as PdfPageRangeParser.PageRangeValidationException).reason,
    )
  }

  @Test
  fun `all workspace ui states start fresh without leftover output or save banners`() {
    val compressImg = CompressImageUiState()
    val resizeImg = ResizeImageUiState()
    val cropImg = CropImageUiState()
    val convertImg = ConvertFormatUiState()
    val passportImg = PassportPhotoUiState()
    val imgToPdf = ImageToPdfUiState()
    val compressPdf = CompressPdfUiState()
    val mergePdf = MergePdfUiState()
    val splitPdf = SplitPdfUiState()
    val pdfToImg = PdfToImageUiState()
    val signPdf = SignPdfUiState()

    listOf(
      compressImg.result to (compressImg.savedNotice to compressImg.savedDisplayName),
      resizeImg.result to (resizeImg.savedNotice to resizeImg.savedDisplayName),
      cropImg.result to (cropImg.savedNotice to cropImg.savedDisplayName),
      convertImg.result to (convertImg.savedNotice to convertImg.savedDisplayName),
      passportImg.result to (passportImg.savedNotice to passportImg.savedDisplayName),
      imgToPdf.result to (imgToPdf.savedNotice to imgToPdf.savedDisplayName),
      compressPdf.result to (compressPdf.savedNotice to compressPdf.savedDisplayName),
      mergePdf.result to (mergePdf.savedNotice to mergePdf.savedDisplayName),
      signPdf.result to (signPdf.savedNotice to signPdf.savedDisplayName),
    ).forEach { (res, saved) ->
      assertNull(res)
      assertNull(saved.first)
      assertNull(saved.second)
    }

    assertTrue(splitPdf.results.isEmpty())
    assertNull(splitPdf.savedNotice)
    assertNull(splitPdf.savedDisplayName)
    assertTrue(pdfToImg.results.isEmpty())
    assertNull(pdfToImg.savedNotice)
    assertNull(pdfToImg.savedDisplayName)
    assertNull(signPdf.activeSignatureBitmap)
    assertEquals(1, signPdf.selectedPage)
  }

  @Test
  fun `pdf signature placement clamps bounds and computes right handed rotation matrices`() {
    val clamped =
      PdfSignaturePlacementHelper.computeVisualPlacementBox(
        centerXNorm = 1.4f,
        centerYNorm = -0.3f,
        widthFraction = 0.40f,
        signatureAspectRatio = 2.0f,
        pageAspectRatio = 0.707f,
      )
    assertTrue(clamped.leftNorm >= 0f && clamped.leftNorm + clamped.widthNorm <= 1.0001f)
    assertTrue(clamped.topNorm >= 0f && clamped.topNorm + clamped.heightNorm <= 1.0001f)

    listOf(0, 90, 180, 270).forEach { rotation ->
      val m =
        PdfSignaturePlacementHelper.computePdfDrawMatrixCoefficients(
          cropLowerLeftX = 10f,
          cropLowerLeftY = 20f,
          cropWidthPt = 600f,
          cropHeightPt = 800f,
          pageRotationDegrees = rotation,
          box = clamped,
        )
      // Determinant must stay positive (upright, never mirrored)
      val det = m.a * m.d - m.b * m.c
      assertTrue("Expected positive determinant for rotation $rotation", det > 0f)

      // All 4 unit-square corners of the signature image must land within crop bounds
      listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f).forEach { (ux, uy) ->
        val px = m.a * ux + m.c * uy + m.tx
        val py = m.b * ux + m.d * uy + m.ty
        assertTrue("Corner x=$px out of crop bounds for rotation $rotation", px in 9.9f..610.1f)
        assertTrue("Corner y=$py out of crop bounds for rotation $rotation", py in 19.9f..820.1f)
      }
    }
  }

  @Test
  fun `history json codec round trips entries with special characters and nulls`() {
    val entries =
      listOf(
        HistoryEntry(
          id = "id-1",
          toolId = ToolId.COMPRESS_PDF,
          displayName = "रसीद \"2026\"\\final.pdf",
          mimeType = "application/pdf",
          sizeBytes = 24576L,
          formattedSize = "24.0 KB",
          status = HistoryStatus.SAVED,
          timestampMillis = 1765000000123L,
          safUriString = "content://com.android.externalstorage/document/123",
          localFilePath = null,
          sourceTempKey = "/tmp/comp.pdf",
        ),
        HistoryEntry(
          id = "id-2",
          toolId = ToolId.SIGN_ON_PDF,
          displayName = "contract_signed.pdf",
          mimeType = "application/pdf",
          sizeBytes = 102400L,
          formattedSize = "100.0 KB",
          status = HistoryStatus.PROCESSED,
          timestampMillis = 1765000005000L,
          safUriString = null,
          localFilePath = "/cache/documate_history/hist_1.pdf",
          sourceTempKey = "/tmp/sign.pdf",
        ),
      )

    val encoded = HistoryJsonCodec.encode(entries)
    val decoded = HistoryJsonCodec.decode(encoded)
    assertEquals(entries, decoded)

    assertTrue(HistoryJsonCodec.decode("").isEmpty())
    assertTrue(HistoryJsonCodec.decode("not json").isEmpty())
  }

  @Test
  fun `history store helper deduplicates saves shares and enforces 30 entry cap`() {
    val initialState = HistoryUiState()
    assertTrue(initialState.entries.isEmpty())
    assertFalse(initialState.isResolvingAction)
    assertNull(initialState.errorMessage)

    val firstProcessed =
      HistoryEntry(
        id = "e1",
        toolId = ToolId.CROP_IMAGE,
        displayName = "id_cropped.png",
        mimeType = "image/png",
        sizeBytes = 12_000L,
        formattedSize = "11.7 KB",
        status = HistoryStatus.PROCESSED,
        timestampMillis = 1000L,
        localFilePath = "/cache/hist_crop.png",
        sourceTempKey = "/work/crop1.png",
      )

    val afterProcessed = HistoryStoreHelper.upsertProcessed(emptyList(), listOf(firstProcessed))
    assertEquals(1, afterProcessed.entries.size)
    assertEquals(HistoryStatus.PROCESSED, afterProcessed.entries.first().status)

    val afterSaved =
      HistoryStoreHelper.markSaved(
        existing = afterProcessed.entries,
        sourceTempKey = "/work/crop1.png",
        toolId = ToolId.CROP_IMAGE,
        displayName = "id_saved.png",
        mimeType = "image/png",
        sizeBytes = 12_000L,
        formattedSize = "11.7 KB",
        safUriString = "content://downloads/42",
        timestampMillis = 2000L,
      )
    assertEquals(1, afterSaved.entries.size)
    assertEquals(HistoryStatus.SAVED, afterSaved.entries.first().status)
    assertNull(afterSaved.entries.first().localFilePath)
    assertEquals("content://downloads/42", afterSaved.entries.first().safUriString)
    assertEquals(listOf("/cache/hist_crop.png"), afterSaved.obsoleteLocalPaths)

    // Sharing an already saved file preserves SAVED status so its external SAF URI stays primary
    val afterSharedSaved =
      HistoryStoreHelper.markShared(
        existing = afterSaved.entries,
        entryId = afterSaved.entries.first().id,
        timestampMillis = 3000L,
      )
    assertEquals(HistoryStatus.SAVED, afterSharedSaved.entries.first().status)

    // Verify 30-entry cap and eviction of obsolete local snapshot paths
    val bulkIncoming =
      (1..35).map { idx ->
        HistoryEntry(
          id = "bulk-$idx",
          toolId = ToolId.COMPRESS_IMAGE,
          displayName = "img_$idx.jpg",
          mimeType = "image/jpeg",
          sizeBytes = 1024L * idx,
          formattedSize = "$idx.0 KB",
          status = HistoryStatus.PROCESSED,
          timestampMillis = 5000L + idx,
          localFilePath = "/cache/bulk_$idx.jpg",
          sourceTempKey = "/work/bulk_$idx.jpg",
        )
      }
    val capped = HistoryStoreHelper.upsertProcessed(emptyList(), bulkIncoming)
    assertEquals(HistoryStoreHelper.MAX_HISTORY_ENTRIES, capped.entries.size)
    assertEquals(5, capped.obsoleteLocalPaths.size)
    assertTrue(capped.entries.first().timestampMillis > capped.entries.last().timestampMillis)
  }
}
