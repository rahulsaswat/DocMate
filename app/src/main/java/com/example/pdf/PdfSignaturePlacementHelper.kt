package com.example.pdf

object PdfSignaturePlacementHelper {
  fun computeVisualPlacementBox(
    centerXNorm: Float,
    centerYNorm: Float,
    widthFraction: Float,
    signatureAspectRatio: Float,
    pageAspectRatio: Float,
  ): SignaturePlacementBox {
    val safeSigAspect = signatureAspectRatio.coerceIn(0.1f, 12f)
    val safePageAspect = pageAspectRatio.coerceIn(0.1f, 12f)

    var widthNorm = widthFraction.coerceIn(0.08f, 0.90f)
    var heightNorm = widthNorm * safePageAspect / safeSigAspect

    if (heightNorm > 0.85f) {
      heightNorm = 0.85f
      widthNorm = (heightNorm * safeSigAspect / safePageAspect).coerceIn(0.05f, 0.90f)
    }

    val minCenterX = widthNorm / 2f
    val maxCenterX = 1f - minCenterX
    val minCenterY = heightNorm / 2f
    val maxCenterY = 1f - minCenterY

    val clampedCx = centerXNorm.coerceIn(minCenterX, maxOf(minCenterX, maxCenterX))
    val clampedCy = centerYNorm.coerceIn(minCenterY, maxOf(minCenterY, maxCenterY))

    val leftNorm = (clampedCx - widthNorm / 2f).coerceIn(0f, maxOf(0f, 1f - widthNorm))
    val topNorm = (clampedCy - heightNorm / 2f).coerceIn(0f, maxOf(0f, 1f - heightNorm))

    return SignaturePlacementBox(
      leftNorm = leftNorm,
      topNorm = topNorm,
      widthNorm = widthNorm,
      heightNorm = heightNorm,
      centerXNorm = clampedCx,
      centerYNorm = clampedCy,
    )
  }

  fun computePdfDrawMatrixCoefficients(
    cropLowerLeftX: Float,
    cropLowerLeftY: Float,
    cropWidthPt: Float,
    cropHeightPt: Float,
    pageRotationDegrees: Int,
    box: SignaturePlacementBox,
  ): PdfMatrixCoefficients {
    val rotation = ((pageRotationDegrees % 360) + 360) % 360
    val safeCropW = cropWidthPt.coerceAtLeast(1f)
    val safeCropH = cropHeightPt.coerceAtLeast(1f)

    val visPageW = if (rotation == 90 || rotation == 270) safeCropH else safeCropW
    val visPageH = if (rotation == 90 || rotation == 270) safeCropW else safeCropH

    val vw = box.widthNorm * visPageW
    val vh = box.heightNorm * visPageH
    val vx = box.leftNorm * visPageW
    val vy = (1f - (box.topNorm + box.heightNorm)) * visPageH

    val x0 = cropLowerLeftX
    val y0 = cropLowerLeftY

    return when (rotation) {
      90 ->
        PdfMatrixCoefficients(
          a = 0f,
          b = vw,
          c = -vh,
          d = 0f,
          tx = x0 + safeCropW - vy,
          ty = y0 + vx,
        )
      180 ->
        PdfMatrixCoefficients(
          a = -vw,
          b = 0f,
          c = 0f,
          d = -vh,
          tx = x0 + safeCropW - vx,
          ty = y0 + safeCropH - vy,
        )
      270 ->
        PdfMatrixCoefficients(
          a = 0f,
          b = -vw,
          c = vh,
          d = 0f,
          tx = x0 + vy,
          ty = y0 + safeCropH - vx,
        )
      else ->
        PdfMatrixCoefficients(
          a = vw,
          b = 0f,
          c = 0f,
          d = vh,
          tx = x0 + vx,
          ty = y0 + vy,
        )
    }
  }
}
