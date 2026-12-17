package com.kejipad.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// Same optical grid, rounded corners, and 1.8-unit line as the KeJi navigation icons.
internal object KeJiAiGlyphs {
    val Conversation = lineIcon(
        "KeJiConversation",
        "M19 5H5Q3.5 5 3.5 6.5V15Q3.5 16.5 5 16.5H7V20L10.5 16.5H19Q20.5 16.5 20.5 15V6.5Q20.5 5 19 5Z M8 9H16 M8 12.5H13",
        "M5 5H19Q20.5 5 20.5 6.5V8H3.5V6.5Q3.5 5 5 5Z"
    )
    val Transcript = lineIcon(
        "KeJiTranscript",
        "M7 3.5H14.5L19.5 8.5V19Q19.5 20.5 18 20.5H7Q5.5 20.5 5.5 19V5Q5.5 3.5 7 3.5Z M14.5 3.5V8.5H19.5 M9 11H16 M9 14.5H16 M9 17.5H13",
        "M14.5 3.5V8.5H19.5Z"
    )
    val Listening = lineIcon(
        "KeJiListening",
        "M5 10V14 M8.5 7.5V16.5 M12 4.5V19.5 M15.5 7.5V16.5 M19 10V14"
    )
    val ImageAnalysis = lineIcon(
        "KeJiImageAnalysis",
        "M5.5 4.5H18.5Q20 4.5 20 6V18Q20 19.5 18.5 19.5H5.5Q4 19.5 4 18V6Q4 4.5 5.5 4.5Z M4 16.5L9 11.5L12.3 14.6L15 11.9L20 16.7 M15.8 8.4H15.9",
        "M4 16.5L9 11.5L12.3 14.6L15 11.9L20 16.7V18Q20 19.5 18.5 19.5H5.5Q4 19.5 4 18Z"
    )
    val Practice = lineIcon(
        "KeJiPractice",
        "M6.5 4H17.5Q19 4 19 5.5V18.5Q19 20 17.5 20H6.5Q5 20 5 18.5V5.5Q5 4 6.5 4Z M8 8.5L9.3 9.8L11.5 7.4 M13.5 8.8H16 M8.5 13H16 M8.5 16.5H14",
        "M6.5 4H17.5Q19 4 19 5.5V7H5V5.5Q5 4 6.5 4Z"
    )
    val Connections = lineIcon(
        "KeJiConnections",
        "M4 7.5V6Q4 4.5 5.5 4.5H18.5Q20 4.5 20 6V7.5Q20 9 18.5 9H5.5Q4 9 4 7.5Z M4 17.8V16.3Q4 14.8 5.5 14.8H18.5Q20 14.8 20 16.3V17.8Q20 19.3 18.5 19.3H5.5Q4 19.3 4 17.8Z M8 6.75H8.1 M8 17.05H8.1 M12 9V14.8",
        "M5.5 4.5H10.5V9H5.5Q4 9 4 7.5V6Q4 4.5 5.5 4.5Z M5.5 14.8H10.5V19.3H5.5Q4 19.3 4 17.8V16.3Q4 14.8 5.5 14.8Z"
    )
}

private fun lineIcon(name: String, outline: String, tonalFill: String? = null): ImageVector {
    val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    if (tonalFill != null) {
        builder.addPath(
            pathData = PathParser().parsePathString(tonalFill).toNodes(),
            fill = SolidColor(Color.Black),
            fillAlpha = 0.19f
        )
    }
    return builder.addPath(
        pathData = PathParser().parsePathString(outline).toNodes(),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round
    ).build()
}
