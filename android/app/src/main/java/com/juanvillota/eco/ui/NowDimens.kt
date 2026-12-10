package com.juanvillota.eco.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Every dimension of the "Ahora" screen, in the design order. This object is
 * separate from [EcoDimens] on purpose: the advanced screen reads `EcoDimens`
 * and must not move when this screen changes.
 *
 * Canvas: 411 x 914 dp. Status 24 + header 56 + gap 8 + camera 216 +
 * conversation 414 + dock 172 + navigation 24 = 914.
 */
object NowDimens {
    // Root
    val ScreenPadding: Dp = 16.dp
    val HeaderGap: Dp = 8.dp

    // Header
    val HeaderMinHeight: Dp = 56.dp
    val HeaderLogo: Dp = 32.dp
    val WordmarkMinHeight: Dp = 48.dp
    val WordmarkGap: Dp = 2.dp
    val StatusPillHeight: Dp = 28.dp
    val StatusDot: Dp = 8.dp
    val StatusDotGap: Dp = 6.dp
    val StatusPillPadding: Dp = 10.dp
    val CameraToggleTouch: Dp = 48.dp
    val CameraToggleCircle: Dp = 40.dp
    val CameraToggleGlyph: Dp = 22.dp

    // Camera band
    val BandRadius: Dp = 14.dp
    val BandBorder: Dp = 1.dp
    val PreviewHeight: Dp = 168.dp
    val PreviewHeightExpanded: Dp = 288.dp
    val ReadoutHeight: Dp = 48.dp
    val CameraOffHeight: Dp = 64.dp
    val CameraOffGlyph: Dp = 22.dp
    val BandControlTouch: Dp = 48.dp
    val GuideWidthFraction: Float = 0.78f
    val GuideRadius: Dp = 8.dp
    val GuideStroke: Dp = 1.dp
    val GuideTickLength: Dp = 14.dp
    val GuideTickStroke: Dp = 1.5.dp
    val BoxRadius: Dp = 6.dp
    val BoxStroke: Dp = 2.dp
    val BoxGlowStroke: Dp = 6.dp
    val CandidateStroke: Dp = 1.5.dp
    val LabelChipHeight: Dp = 24.dp
    val LabelChipRadius: Dp = 6.dp
    val LabelChipGap: Dp = 4.dp

    // Conversation
    val ConversationPaddingH: Dp = 16.dp
    val ConversationPaddingV: Dp = 8.dp
    val EntryGap: Dp = 10.dp
    val PersonMaxWidth: Dp = 296.dp
    val PersonRadius: Dp = 18.dp
    val PersonRadiusTail: Dp = 6.dp
    val PersonPaddingH: Dp = 12.dp
    val PersonPaddingV: Dp = 9.dp
    val EcoMaxWidth: Dp = 334.dp
    val EcoRuleWidth: Dp = 2.dp
    val EcoSurfaceRadius: Dp = 14.dp
    val EcoRuleInset: Dp = 12.dp
    val VisionMinHeight: Dp = 64.dp
    val VisionRadius: Dp = 12.dp
    val VisionPadding: Dp = 12.dp
    val ConfidenceBarWidth: Dp = 56.dp
    val ConfidenceBarHeight: Dp = 3.dp
    val EmptyTitleMaxWidth: Dp = 300.dp
    val EmptyBodyMaxWidth: Dp = 280.dp
    val SampleChipHeight: Dp = 48.dp
    val SampleGlyph: Dp = 16.dp
    val NewMessagesPillHeight: Dp = 36.dp

    // Count rail
    val CountRailHeight: Dp = 108.dp
    val CountRailRadius: Dp = 14.dp
    val CountRailPadding: Dp = 12.dp

    // Dock
    val DockMinHeight: Dp = 172.dp
    val DockStripHeight: Dp = 48.dp
    val DockOrbRowHeight: Dp = 116.dp
    val DockTopGap: Dp = 4.dp
    val DockBottomGap: Dp = 3.dp
    val SideTouch: Dp = 48.dp
    val SideGlyph: Dp = 22.dp
    val SideGap: Dp = 8.dp
    val DockHorizontalPadding: Dp = 16.dp

    // Seal
    val SealDisc: Dp = 88.dp
    val SealHalo: Dp = 116.dp
    val SealTouch: Dp = 96.dp
    val SealRingRadius: Dp = 52.dp
    val SealRingStroke: Dp = 1.5.dp
    val SealRingGlow: Dp = 6.dp
    val SealGuillocheRadius: Dp = 56.dp
    val SealGlyph: Dp = 24.dp
    val SealInnerHairlineInset: Dp = 8.dp
    val SealTickCount: Int = 36
    val SealTickLength: Dp = 3.dp

    // Hands-free chip
    val HandsFreeChipHeight: Dp = 32.dp
    val HandsFreeGlyph: Dp = 16.dp

    // Notice
    val NoticeRadius: Dp = 12.dp
    val NoticeBottomGap: Dp = 40.dp
    val NoticeCloseTouch: Dp = 40.dp
    val NoticeMaxLines: Int = 2

    // Sheets
    val SheetCorner: Dp = 24.dp
    val SheetRowHeight: Dp = 56.dp
    val SheetSampleRowHeight: Dp = 48.dp
    val SheetGlyph: Dp = 20.dp
    val DragHandleWidth: Dp = 32.dp
    val DragHandleHeight: Dp = 4.dp
    val ComposerFieldMinHeight: Dp = 56.dp
    val ComposerChipHeight: Dp = 40.dp
    val ComposerSendHeight: Dp = 48.dp

    // Gesture
    val CancelDragThreshold: Dp = 80.dp
    val CancelArmThreshold: Dp = 28.dp
    val TapLatchMs: Long = 260L
    val MaxTalkMs: Long = 60_000L
    val TapsWindowMs: Long = 2_500L

    // Motion
    const val PressMs = 120
    const val LatchMs = 1800
    const val OrbitMs = 1100
    const val SpeakingRingMs = 2400
    const val VisionDrawMs = 320
    const val VisionChipMs = 160
    const val MessageEnterMs = 180
    const val CaretMs = 530
    const val ExpandMs = 260
    const val CountMs = 240
    const val NoticeInMs = 180
    const val NoticeOutMs = 120
    const val NewMessagesMs = 140
    const val LevelSmoothMs = 90
}
